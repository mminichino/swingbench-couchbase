package com.codelry.util.database.swingbench.keys;

import com.couchbase.client.core.error.DocumentNotFoundException;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.kv.IncrementOptions;
import com.couchbase.client.java.kv.UpsertOptions;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Monotonic ids spread across several counter documents so creates do not queue on one key.
 * Loaded ids stay {@code 1..base-1}. Runtime ids are {@code base + shard} and then step by
 * {@link #SHARDS}, so they never collide with the loaded range or with each other.
 */
public final class Counters {
    public static final int SHARDS = 32;

    public static final String CUSTOMER_SEQ = "customer_seq";
    public static final String ADDRESS_SEQ = "address_seq";
    public static final String CARD_SEQ = "card_details_seq";
    public static final String ORDERS_SEQ = "orders_seq";

    private final Collection counters;
    private final ConcurrentHashMap<String, Long> bases = new ConcurrentHashMap<>();

    public Counters(Collection counters) {
        this.counters = counters;
    }

    public static long idFromShard(long base, long shardValue, int shard) {
        return base + (shardValue - 1) * SHARDS + shard;
    }

    public long next(String name) {
        int shard = ThreadLocalRandom.current().nextInt(SHARDS);
        long raw = counters.binary().increment(name + "::" + shard, IncrementOptions.incrementOptions()
                .delta(1)
                .initial(1)
                .timeout(Duration.ofSeconds(5))).content();
        return idFromShard(base(name), raw, shard);
    }

    public void ensure(String name, long nextId) {
        counters.upsert(name + "::base", JsonObject.create().put("next", nextId),
                UpsertOptions.upsertOptions().timeout(Duration.ofSeconds(5)));
        bases.put(name, nextId);
    }

    private long base(String name) {
        return bases.computeIfAbsent(name, this::readBase);
    }

    private long readBase(String name) {
        try {
            Long next = counters.get(name + "::base").contentAsObject().getLong("next");
            return next == null || next < 1 ? 1L : next;
        } catch (DocumentNotFoundException e) {
            return 1L;
        }
    }
}
