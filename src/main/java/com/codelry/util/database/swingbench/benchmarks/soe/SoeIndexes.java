package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.couchbase.client.core.error.IndexExistsException;
import com.couchbase.client.java.Cluster;
import com.couchbase.client.java.manager.query.CreatePrimaryQueryIndexOptions;
import com.couchbase.client.java.manager.query.CreateQueryIndexOptions;
import com.couchbase.client.java.manager.query.QueryIndexManager;

import java.time.Duration;
import java.util.Arrays;

public final class SoeIndexes {
    private SoeIndexes() {
    }

    public static void createAll(CouchbaseSession session, String bucket, String scope) {
        Cluster cluster = session.cluster();
        QueryIndexManager idx = cluster.queryIndexes();
        Duration timeout = Duration.ofSeconds(120);

        for (String coll : SoeSchema.COLLECTIONS) {
            try {
                idx.createPrimaryIndex(bucket, CreatePrimaryQueryIndexOptions.createPrimaryQueryIndexOptions()
                        .scopeName(scope)
                        .collectionName(coll)
                        .ignoreIfExists(true)
                        .timeout(timeout));
            } catch (IndexExistsException ignored) {
            }
        }

        create(idx, bucket, scope, SoeSchema.CUSTOMERS, "idx_cust_name",
                "cust_last_name", "cust_first_name");
        // Functional lower() index via SQL++ for name lookups
        try {
            cluster.query("CREATE INDEX `idx_cust_name_lower` IF NOT EXISTS ON `" + bucket + "`.`" + scope
                    + "`.`" + SoeSchema.CUSTOMERS + "`(LOWER(cust_last_name), LOWER(cust_first_name))",
                    CouchbaseSession.queryOptions());
        } catch (Exception e) {
            System.err.println("idx_cust_name_lower: " + e.getMessage());
        }
        create(idx, bucket, scope, SoeSchema.ADDRESSES, "idx_addr_cust", "customer_id");
        create(idx, bucket, scope, SoeSchema.CARD_DETAILS, "idx_card_cust", "customer_id");
        create(idx, bucket, scope, SoeSchema.ORDERS, "idx_ord_cust", "customer_id");
        create(idx, bucket, scope, SoeSchema.ORDERS, "idx_ord_status", "order_status");
        create(idx, bucket, scope, SoeSchema.ORDERS, "idx_ord_wh_status", "warehouse_id", "order_status");
        create(idx, bucket, scope, SoeSchema.ORDERS, "idx_ord_sales", "sales_rep_id");
        create(idx, bucket, scope, SoeSchema.ORDERS, "idx_ord_date", "order_date");
        create(idx, bucket, scope, SoeSchema.ORDER_ITEMS, "idx_oi_order", "order_id");
        create(idx, bucket, scope, SoeSchema.ORDER_ITEMS, "idx_oi_product", "product_id");
        create(idx, bucket, scope, SoeSchema.INVENTORIES, "idx_inv_product", "product_id");
        create(idx, bucket, scope, SoeSchema.INVENTORIES, "idx_inv_warehouse", "warehouse_id");
        create(idx, bucket, scope, SoeSchema.PRODUCT_INFORMATION, "idx_prod_cat", "category_id");
        create(idx, bucket, scope, SoeSchema.PRODUCT_INFORMATION, "idx_prod_supplier", "supplier_id");

        // Build / wait briefly
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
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
