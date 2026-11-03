package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.framework.SwingBenchTask;
import com.codelry.util.database.swingbench.keys.Counters;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.kv.GetResult;
import com.couchbase.client.java.kv.UpsertOptions;
import com.couchbase.client.java.query.QueryOptions;
import com.couchbase.client.java.query.QueryResult;
import com.couchbase.client.java.query.QueryScanConsistency;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public abstract class OrderEntryProcess extends SwingBenchTask {
    static final int MIN_CATEGORY = 1;
    static final int MAX_CATEGORY = 199;
    static final int MAX_BROWSE_CATEGORY = 24;
    static final int MAX_CREDITLIMIT = 5000;
    static final int MIN_CREDITLIMIT = 100;
    static final int MIN_SALESID = 145;
    static final int MAX_SALESID = 171;
    static final int MIN_PRODS_TO_BUY = 2;
    static final int MAX_PRODS_TO_BUY = 6;
    static final int MIN_PROD_ID = 1;
    static final int MAX_PROD_ID = 1000;
    static final int HOUSE_NO_RANGE = 200;
    static final int MIN_COST_DELIVERY = 1;
    static final int MAX_COST_DELIVERY = 5;
    static final int AWAITING_PROCESSING = 4;
    static final int ORDER_PROCESSED = 10;

    static int MIN_WAREHOUSE_ID = 1;
    static int MAX_WAREHOUSE_ID = 1000;
    static long MIN_CUSTID = 1;
    static volatile long MAX_CUSTID = 0;
    static long MIN_ORDERID = 1;
    static long MAX_ORDERID = 1;

    private static final Object LOCK = new Object();

    protected Scope soeScope(Map<String, Object> params) {
        CouchbaseSession session = session(params);
        String scopeName = (String) params.getOrDefault(SCOPE, SoeSchema.SCOPE);
        if (scopeName == null || scopeName.isBlank()) {
            scopeName = SoeSchema.SCOPE;
        }
        return session.scope(scopeName);
    }

    protected Counters counters(Scope scope) {
        return new Counters(scope.collection(SoeSchema.COUNTERS));
    }

    protected void loadMetadata(Map<String, Object> params) throws SwingBenchException {
        if (MAX_CUSTID != 0) {
            return;
        }
        synchronized (LOCK) {
            if (MAX_CUSTID != 0) {
                return;
            }
            try {
                Scope scope = soeScope(params);
                Collection meta = scope.collection(SoeSchema.ORDERENTRY_METADATA);
                try {
                    JsonObject minC = meta.get(DocumentKeys.metadata("SOE_MIN_CUSTOMER_ID")).contentAsObject();
                    JsonObject maxC = meta.get(DocumentKeys.metadata("SOE_MAX_CUSTOMER_ID")).contentAsObject();
                    MIN_CUSTID = Long.parseLong(minC.getString("metadata_value"));
                    MAX_CUSTID = Long.parseLong(maxC.getString("metadata_value"));
                    try {
                        MIN_ORDERID = Long.parseLong(meta.get(DocumentKeys.metadata("SOE_MIN_ORDER_ID"))
                                .contentAsObject().getString("metadata_value"));
                        MAX_ORDERID = Long.parseLong(meta.get(DocumentKeys.metadata("SOE_MAX_ORDER_ID"))
                                .contentAsObject().getString("metadata_value"));
                    } catch (Exception ignored) {
                    }
                } catch (Exception e) {
                    // Fall back to query
                    CouchbaseSession session = session(params);
                    String bucket = session.connectionConfig().bucket;
                    String sn = scope.name();
                    String q = "SELECT MIN(customer_id) AS mn, MAX(customer_id) AS mx FROM `"
                            + bucket + "`.`" + sn + "`.`" + SoeSchema.CUSTOMERS + "`";
                    QueryResult rs = session.cluster().query(q, QueryOptions.queryOptions()
                            .scanConsistency(QueryScanConsistency.REQUEST_PLUS));
                    if (!rs.rowsAsObject().isEmpty()) {
                        JsonObject row = rs.rowsAsObject().get(0);
                        MIN_CUSTID = row.getLong("mn") == null ? 1 : row.getLong("mn");
                        MAX_CUSTID = row.getLong("mx") == null ? 1 : row.getLong("mx");
                    } else {
                        MIN_CUSTID = 1;
                        MAX_CUSTID = 1;
                    }
                }
                loadWarehouseRange(params);
            } catch (Exception e) {
                throw new SwingBenchException("Failed to load SOE metadata", e);
            }
        }
    }

    protected void loadWarehouseRange(Map<String, Object> params) {
        try {
            CouchbaseSession session = session(params);
            Scope scope = soeScope(params);
            String q = "SELECT MIN(warehouse_id) AS mn, MAX(warehouse_id) AS mx FROM `"
                    + session.connectionConfig().bucket + "`.`" + scope.name() + "`.`"
                    + SoeSchema.WAREHOUSES + "`";
            QueryResult rs = session.cluster().query(q, QueryOptions.queryOptions()
                    .scanConsistency(QueryScanConsistency.REQUEST_PLUS));
            if (!rs.rowsAsObject().isEmpty()) {
                JsonObject row = rs.rowsAsObject().get(0);
                if (row.getInt("mn") != null) {
                    MIN_WAREHOUSE_ID = row.getInt("mn");
                }
                if (row.getInt("mx") != null) {
                    MAX_WAREHOUSE_ID = row.getInt("mx");
                }
            }
        } catch (Exception ignored) {
        }
    }

    protected void logon(Scope scope, long custId) {
        long id = counters(scope).next(Counters.LOGON_SEQ);
        JsonObject doc = JsonObject.create()
                .put("logon_id", id)
                .put("customer_id", custId)
                .put("logon_date", Instant.now().toString());
        scope.collection(SoeSchema.LOGON).upsert(DocumentKeys.logon(id), doc, UpsertOptions.upsertOptions());
    }

    protected void getCustomerDetails(Scope scope, long custId) {
        try {
            scope.collection(SoeSchema.CUSTOMERS).get(DocumentKeys.customer(custId));
        } catch (Exception ignored) {
        }
    }

    protected List<Long> getCustomerDetailsByName(CouchbaseSession session, Scope scope,
                                                  String firstName, String lastName) {
        String q = "SELECT customer_id FROM `" + session.connectionConfig().bucket + "`.`"
                + scope.name() + "`.`" + SoeSchema.CUSTOMERS + "` "
                + "WHERE LOWER(cust_last_name) = LOWER($last) AND LOWER(cust_first_name) = LOWER($first) LIMIT 4";
        List<JsonObject> rows = session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("last", lastName).put("first", firstName)))
                .flatMapMany(result -> result.rowsAsObject())
                .collectList()
                .block();
        List<Long> ids = new ArrayList<>();
        if (rows != null) {
            for (JsonObject row : rows) {
                Number id = row.getNumber("customer_id");
                if (id != null) {
                    ids.add(id.longValue());
                }
            }
        }
        return ids;
    }

    protected void getAddressDetails(CouchbaseSession session, Scope scope, long custId) {
        String q = "SELECT META().id FROM `" + session.connectionConfig().bucket + "`.`"
                + scope.name() + "`.`" + SoeSchema.ADDRESSES + "` WHERE customer_id = $cid LIMIT 4";
        session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("cid", custId)))
                .flatMapMany(r -> r.rowsAsObject())
                .then()
                .block();
    }

    protected void getCardDetails(CouchbaseSession session, Scope scope, long custId) {
        String q = "SELECT META().id FROM `" + session.connectionConfig().bucket + "`.`"
                + scope.name() + "`.`" + SoeSchema.CARD_DETAILS + "` WHERE customer_id = $cid LIMIT 4";
        session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("cid", custId)))
                .flatMapMany(r -> r.rowsAsObject())
                .then()
                .block();
    }

    protected List<Long> getOrdersByCustomer(CouchbaseSession session, Scope scope, long custId) {
        String q = "SELECT order_id FROM `" + session.connectionConfig().bucket + "`.`"
                + scope.name() + "`.`" + SoeSchema.ORDERS + "` WHERE customer_id = $cid LIMIT 4";
        List<JsonObject> rows = session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("cid", custId)))
                .flatMapMany(r -> r.rowsAsObject())
                .collectList()
                .block();
        List<Long> ids = new ArrayList<>();
        if (rows != null) {
            for (JsonObject row : rows) {
                Number id = row.getNumber("order_id");
                if (id != null) {
                    ids.add(id.longValue());
                }
            }
        }
        return ids;
    }

    protected double getProductDetailsById(Scope scope, int prodId) {
        try {
            GetResult gr = scope.collection(SoeSchema.PRODUCT_INFORMATION).get(DocumentKeys.product(prodId));
            Number price = gr.contentAsObject().getNumber("list_price");
            return price == null ? prodId : price.doubleValue();
        } catch (Exception e) {
            return prodId;
        }
    }

    protected List<ProductDetails> getProductDetailsByCategory(CouchbaseSession session, Scope scope, int catId) {
        int warehouseId = RandomGenerator.randomInteger(MIN_WAREHOUSE_ID, MAX_WAREHOUSE_ID);
        String q = "SELECT p.product_id, i.quantity_on_hand, p.list_price "
                + "FROM `" + session.connectionConfig().bucket + "`.`" + scope.name() + "`.`"
                + SoeSchema.PRODUCT_INFORMATION + "` p "
                + "JOIN `" + session.connectionConfig().bucket + "`.`" + scope.name() + "`.`"
                + SoeSchema.INVENTORIES + "` i ON p.product_id = i.product_id "
                + "WHERE p.category_id = $cat AND i.warehouse_id = $wh LIMIT 3";
        List<JsonObject> rows = session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("cat", catId).put("wh", warehouseId)))
                .flatMapMany(r -> r.rowsAsObject())
                .collectList()
                .block();
        List<ProductDetails> list = new ArrayList<>();
        if (rows != null) {
            for (JsonObject row : rows) {
                Number pid = row.getNumber("product_id");
                Number qoh = row.getNumber("quantity_on_hand");
                Number price = row.getNumber("list_price");
                if (pid != null) {
                    list.add(new ProductDetails(
                            pid.intValue(),
                            warehouseId,
                            qoh == null ? 0 : qoh.intValue(),
                            price == null ? pid.doubleValue() : price.doubleValue()));
                }
            }
        }
        return list;
    }

    public static final class ProductDetails {
        public final int productID;
        public final int warehouseID;
        public final int quantityAvailable;
        public final double price;

        public ProductDetails(int productID, int warehouseID, int quantityAvailable, double price) {
            this.productID = productID;
            this.warehouseID = warehouseID;
            this.quantityAvailable = quantityAvailable;
            this.price = price;
        }
    }
}
