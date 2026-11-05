package com.codelry.util.database.swingbench.connection;

import com.codelry.util.database.swingbench.config.WorkloadConfig;
import com.couchbase.client.core.env.PasswordAuthenticator;
import com.couchbase.client.core.env.ThresholdLoggingTracerConfig;
import com.couchbase.client.core.error.BucketExistsException;
import com.couchbase.client.core.error.BucketNotFoundException;
import com.couchbase.client.core.io.CollectionIdentifier;
import com.couchbase.client.java.Bucket;
import com.couchbase.client.java.Cluster;
import com.couchbase.client.java.ClusterOptions;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.env.ClusterEnvironment;
import com.couchbase.client.java.manager.bucket.BucketSettings;
import com.couchbase.client.java.manager.bucket.CreateBucketOptions;
import com.couchbase.client.java.manager.bucket.StorageBackend;
import com.couchbase.client.java.manager.collection.CollectionManager;
import com.couchbase.client.java.manager.collection.CollectionSpec;
import com.couchbase.client.java.manager.collection.ScopeSpec;
import com.couchbase.client.java.kv.PersistTo;
import com.couchbase.client.java.kv.ReplicateTo;
import com.couchbase.client.java.query.QueryOptions;
import com.couchbase.client.java.transactions.config.TransactionsConfig;

import java.time.Duration;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cluster/bucket/session holder. Durability defaults to NONE (eventual).
 */
public final class CouchbaseSession implements AutoCloseable {
    /** Data service quota for buckets this port creates. 4 GiB. */
    public static final int BUCKET_RAM_QUOTA_MB = 4 * 1024;
    /**
     * Query calls slower than this are logged by the SDK threshold tracer.
     * The SDK default is 1s, which flags normal CREATE INDEX round-trips.
     */
    private static final Duration QUERY_TRACER_THRESHOLD = Duration.ofSeconds(30);
    /** SDK 3 name for the KV socket count previously called kvEndpoints. */
    private static final int KV_ENDPOINTS = 8;
    /** Sent as the Query service max_parallelism. Zero leaves parallelism to the server. */
    private static final int QUERY_MAX_PARALLELISM = 0;
    private final Cluster cluster;
    private final Bucket bucket;
    private final String defaultScope;
    private final WorkloadConfig.ConnectionConfig connectionConfig;

    private CouchbaseSession(Cluster cluster, Bucket bucket, String defaultScope,
                             WorkloadConfig.ConnectionConfig connectionConfig) {
        this.cluster = cluster;
        this.bucket = bucket;
        this.defaultScope = defaultScope;
        this.connectionConfig = connectionConfig;
    }

    /** Query options used by every SQL++ call this port issues. */
    public static QueryOptions queryOptions() {
        return QueryOptions.queryOptions().maxParallelism(QUERY_MAX_PARALLELISM);
    }

    public static CouchbaseSession connect(WorkloadConfig.ConnectionConfig cfg) {
        ClusterEnvironment.Builder envBuilder = ClusterEnvironment.builder()
                .timeoutConfig(t -> t
                        .kvTimeout(Duration.ofSeconds(cfg.kvTimeoutSeconds))
                        .queryTimeout(Duration.ofSeconds(cfg.queryTimeoutSeconds))
                        .connectTimeout(Duration.ofSeconds(20)))
                .transactionsConfig(TransactionsConfig.builder()
                        .timeout(Duration.ofSeconds(Math.max(15, cfg.queryTimeoutSeconds))))
                .thresholdLoggingTracerConfig(ThresholdLoggingTracerConfig.builder()
                        .queryThreshold(QUERY_TRACER_THRESHOLD))
                .ioConfig(io -> io.numKvConnections(KV_ENDPOINTS));

        ClusterEnvironment env = envBuilder.build();
        ClusterOptions options = ClusterOptions
                .clusterOptions(PasswordAuthenticator.builder()
                        .username(cfg.username)
                        .password(cfg.password)
                        .build())
                .environment(env);

        Cluster cluster = Cluster.connect(cfg.connectionString, options);
        // Cluster-level readiness (no bucket open yet)
        cluster.waitUntilReady(Duration.ofSeconds(60));

        if (cfg.createBucketIfMissing) {
            ensureBucket(cluster, cfg);
        }

        waitForBucketPresent(cluster, cfg.bucket, Duration.ofSeconds(120));

        Bucket bucket;
        try {
            bucket = cluster.bucket(cfg.bucket);
            bucket.waitUntilReady(Duration.ofSeconds(120));
        } catch (BucketNotFoundException e) {
            throw new IllegalStateException(
                    "Bucket '" + cfg.bucket + "' not found. Set connection.createBucketIfMissing: true "
                            + "or create the bucket first.", e);
        }

        return new CouchbaseSession(cluster, bucket, cfg.scope, cfg);
    }

    private static void ensureBucket(Cluster cluster, WorkloadConfig.ConnectionConfig cfg) {
        boolean exists = cluster.buckets().getAllBuckets().containsKey(cfg.bucket);
        if (exists) {
            System.out.println("Bucket '" + cfg.bucket + "' already exists");
            return;
        }
        try {
            StorageBackend backend = "magma".equalsIgnoreCase(cfg.storageBackend)
                    ? StorageBackend.MAGMA
                    : StorageBackend.COUCHSTORE;
            BucketSettings settings = BucketSettings.create(cfg.bucket)
                    .ramQuotaMB(BUCKET_RAM_QUOTA_MB)
                    .numReplicas(0)
                    .flushEnabled(true)
                    .storageBackend(backend);
            System.out.println("Creating bucket '" + cfg.bucket + "' storageBackend=" + cfg.storageBackend
                    + " ramQuotaMB=" + BUCKET_RAM_QUOTA_MB);
            cluster.buckets().createBucket(settings, CreateBucketOptions.createBucketOptions());
        } catch (BucketExistsException ignored) {
            System.out.println("Bucket '" + cfg.bucket + "' created concurrently");
        } catch (Exception e) {
            // Magma may be unavailable on some deployments — fall back to couchstore
            if ("magma".equalsIgnoreCase(cfg.storageBackend)) {
                System.err.println("Magma create failed (" + e.getMessage() + "); retrying with couchstore");
                try {
                    BucketSettings settings = BucketSettings.create(cfg.bucket)
                            .ramQuotaMB(BUCKET_RAM_QUOTA_MB)
                            .numReplicas(0)
                            .flushEnabled(true)
                            .storageBackend(StorageBackend.COUCHSTORE);
                    cluster.buckets().createBucket(settings, CreateBucketOptions.createBucketOptions());
                } catch (BucketExistsException ignored) {
                    // ok
                }
            } else {
                throw e;
            }
        }
    }

    private static void waitForBucketPresent(Cluster cluster, String bucketName, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            try {
                if (cluster.buckets().getAllBuckets().containsKey(bucketName)) {
                    // Give KV a moment after management API reports the bucket
                    Thread.sleep(2000);
                    return;
                }
            } catch (Exception ignored) {
                // keep polling
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted waiting for bucket " + bucketName, ie);
            }
        }
        throw new IllegalStateException("Timed out waiting for bucket '" + bucketName + "' to appear");
    }

    public void ensureScopeAndCollections(String scopeName, Set<String> collections) {
        CollectionManager mgr = bucket.collections();
        Set<String> scopes = mgr.getAllScopes().stream().map(ScopeSpec::name).collect(Collectors.toSet());
        if (!scopes.contains(scopeName)) {
            mgr.createScope(scopeName);
        }
        Set<String> existing = mgr.getScope(scopeName).collections().stream()
                .map(CollectionSpec::name)
                .collect(Collectors.toSet());
        for (String coll : collections) {
            if (!existing.contains(coll)
                    && !CollectionIdentifier.DEFAULT_COLLECTION.equals(coll)) {
                mgr.createCollection(CollectionSpec.create(coll, scopeName));
            }
        }
        // Brief wait for query service visibility
        try {
            Thread.sleep(500);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    public Cluster cluster() {
        return cluster;
    }

    public Bucket bucket() {
        return bucket;
    }

    public Scope scope() {
        if (defaultScope == null || defaultScope.isBlank()) {
            return bucket.defaultScope();
        }
        return bucket.scope(defaultScope);
    }

    public Scope scope(String name) {
        return bucket.scope(name);
    }

    public Collection collection(String name) {
        return scope().collection(name);
    }

    public Collection collection(String scopeName, String collectionName) {
        return bucket.scope(scopeName).collection(collectionName);
    }

    public WorkloadConfig.ConnectionConfig connectionConfig() {
        return connectionConfig;
    }

    public PersistTo persistTo() {
        return PersistTo.NONE;
    }

    public ReplicateTo replicateTo() {
        return ReplicateTo.NONE;
    }

    @Override
    public void close() {
        cluster.disconnect();
    }
}
