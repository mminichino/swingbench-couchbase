package com.codelry.util.database.swingbench.wizard;

import com.couchbase.client.java.Collection;
import com.couchbase.client.java.json.JsonObject;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.LongAdder;

/**
 * Pipelined KV upserts via the reactive SDK with bounded in-flight concurrency.
 * Used by wizard data loads only — not scenario/transaction code.
 */
public final class KvBatchUpserter {
    private final int concurrency;
    private final LongAdder documents = new LongAdder();
    private final LongAdder batches = new LongAdder();

    public KvBatchUpserter(int concurrency) {
        this.concurrency = Math.max(1, concurrency);
    }

    public int concurrency() {
        return concurrency;
    }

    public long documentsUpserted() {
        return documents.sum();
    }

    /** Number of reactive upsert batches submitted (one per {@code upsertFlux} / {@code upsertAll}). */
    public long batchesCompleted() {
        return batches.sum();
    }

    public static Doc doc(Collection collection, String id, JsonObject content) {
        return new Doc(collection, id, content);
    }

    public void upsertAll(Iterable<Doc> docs) {
        upsertFlux(Flux.fromIterable(docs));
    }

    /**
     * Upserts a reactive stream of documents. Prefer {@link Flux#range} / generators
     * over materializing large lists so heap stays bounded.
     */
    public void upsertFlux(Flux<Doc> docs) {
        batches.increment();
        try {
            docs.flatMap(this::upsertOne, concurrency)
                    .then()
                    .block();
        } catch (RuntimeException e) {
            Throwable root = e.getCause() != null ? e.getCause() : e;
            throw new IllegalStateException("KV batch upsert failed: " + root.getMessage(), e);
        }
    }

    private Mono<Void> upsertOne(Doc doc) {
        return doc.collection.reactive()
                .upsert(doc.id, doc.content)
                .doOnSuccess(ignored -> documents.increment())
                .then();
    }

    public record Doc(Collection collection, String id, JsonObject content) {
        public Doc {
            if (collection == null) {
                throw new IllegalArgumentException("collection");
            }
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("id");
            }
            if (content == null) {
                throw new IllegalArgumentException("content");
            }
        }
    }
}
