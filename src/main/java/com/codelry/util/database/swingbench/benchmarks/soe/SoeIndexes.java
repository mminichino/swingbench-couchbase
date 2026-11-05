package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.couchbase.client.java.Cluster;
import com.couchbase.client.java.manager.query.CreateQueryIndexOptions;
import com.couchbase.client.java.manager.query.QueryIndexManager;

import java.time.Duration;
import java.util.Arrays;

/**
 * Secondary indexes for the queries that remain after the document migration.
 * Key-value paths (customer, product, inventory, order lines, category browse) are not indexed.
 */
public final class SoeIndexes {
    private SoeIndexes() {
    }

    public static void createAll(CouchbaseSession session, String bucket, String scope) {
        Cluster cluster = session.cluster();
        QueryIndexManager idx = cluster.queryIndexes();
        create(idx, bucket, scope, SoeSchema.CUSTOMERS, "idx_cust_name_lc",
                "cust_last_name_lc", "cust_first_name_lc", "customer_id");
        create(idx, bucket, scope, SoeSchema.ORDERS, "idx_ord_cust", "customer_id", "order_id");
        create(idx, bucket, scope, SoeSchema.ORDERS, "idx_ord_sales",
                "sales_rep_id", "order_total", "order_date", "cust_first_name", "cust_last_name");
        create(idx, bucket, scope, SoeSchema.ORDERS, "idx_ord_wh_date",
                "warehouse_id", "order_date", "order_total");
        create(idx, bucket, scope, SoeSchema.ORDERS, "idx_ord_wh_mode",
                "warehouse_id", "order_mode", "order_total");
    }

    private static void create(QueryIndexManager idx, String bucket, String scope, String collection,
                               String name, String... fields) {
        try {
            idx.createIndex(bucket, name, Arrays.asList(fields),
                    CreateQueryIndexOptions.createQueryIndexOptions()
                            .scopeName(scope)
                            .collectionName(collection)
                            .ignoreIfExists(true)
                            .timeout(Duration.ofSeconds(120)));
        } catch (Exception e) {
            System.err.println("Index " + name + " warning: " + e.getMessage());
        }
    }
}
