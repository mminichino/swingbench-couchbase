package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.framework.SwingBenchTask;
import com.codelry.util.database.swingbench.keys.Counters;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.core.error.DocumentNotFoundException;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonArray;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.kv.GetResult;
import com.couchbase.client.java.kv.UpsertOptions;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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
                    throw new SwingBenchException("SOE customer metadata is missing. Reload with oewizard.", e);
                }
                loadWarehouseRange(params);
            } catch (Exception e) {
                throw new SwingBenchException("Failed to load SOE metadata", e);
            }
        }
    }

    protected void loadWarehouseRange(Map<String, Object> params) {
        try {
            Collection meta = soeScope(params).collection(SoeSchema.ORDERENTRY_METADATA);
            MIN_WAREHOUSE_ID = Integer.parseInt(meta.get(DocumentKeys.metadata("SOE_MIN_WAREHOUSE_ID"))
                    .contentAsObject().getString("metadata_value"));
            MAX_WAREHOUSE_ID = Integer.parseInt(meta.get(DocumentKeys.metadata("SOE_MAX_WAREHOUSE_ID"))
                    .contentAsObject().getString("metadata_value"));
        } catch (Exception ignored) {
            MIN_WAREHOUSE_ID = 1;
            MAX_WAREHOUSE_ID = 1000;
        }
    }

    protected void logon(Scope scope, long custId) {
        String key = DocumentKeys.newLogon();
        JsonObject doc = JsonObject.create()
                .put("logon_id", key.substring("logon::".length()))
                .put("customer_id", custId)
                .put("logon_date", Instant.now().toString());
        scope.collection(SoeSchema.LOGON).upsert(key, doc, UpsertOptions.upsertOptions());
    }

    protected JsonObject readCustomer(Scope scope, long custId) {
        try {
            return scope.collection(SoeSchema.CUSTOMERS).get(DocumentKeys.customer(custId)).contentAsObject();
        } catch (Exception e) {
            return null;
        }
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
                + "WHERE cust_last_name_lc = $last AND cust_first_name_lc = $first LIMIT 4";
        List<JsonObject> rows = session.cluster().reactive().query(q, CouchbaseSession.queryOptions()
                        .parameters(JsonObject.create()
                                .put("last", lastName == null ? "" : lastName.toLowerCase(Locale.ROOT))
                                .put("first", firstName == null ? "" : firstName.toLowerCase(Locale.ROOT))))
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

    /** Preferred address lives on the customer. The read is the customer document. */
    protected void getAddressDetails(JsonObject customer) {
        if (customer == null) {
            return;
        }
        JsonArray addresses = customer.getArray("addresses");
        if (addresses != null && !addresses.isEmpty()) {
            addresses.getObject(0).get("address_id");
        }
    }

    /** Preferred card lives on the customer. The read is the customer document. */
    protected void getCardDetails(JsonObject customer) {
        if (customer == null) {
            return;
        }
        JsonArray cards = customer.getArray("cards");
        if (cards != null && !cards.isEmpty()) {
            cards.getObject(0).get("card_id");
        }
    }

    protected List<Long> getOrdersByCustomer(CouchbaseSession session, Scope scope, long custId) {
        String q = "SELECT order_id FROM `" + session.connectionConfig().bucket + "`.`"
                + scope.name() + "`.`" + SoeSchema.ORDERS + "` WHERE customer_id = $cid LIMIT 4";
        List<JsonObject> rows = session.cluster().reactive().query(q, CouchbaseSession.queryOptions()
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

    protected List<ProductDetails> getProductDetailsByCategory(Scope scope, int catId) {
        int warehouseId = RandomGenerator.randomInteger(MIN_WAREHOUSE_ID, MAX_WAREHOUSE_ID);
        JsonObject category;
        try {
            category = scope.collection(SoeSchema.CATEGORIES)
                    .get(DocumentKeys.category(catId)).contentAsObject();
        } catch (DocumentNotFoundException e) {
            return List.of();
        }
        JsonArray products = category.getArray("products");
        if (products == null || products.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = new ArrayList<>(products.size());
        Map<Integer, Double> prices = new HashMap<>();
        for (int i = 0; i < products.size(); i++) {
            JsonObject product = products.getObject(i);
            Integer pid = product.getInt("product_id");
            if (pid == null) {
                continue;
            }
            ids.add(pid);
            Number price = product.getNumber("list_price");
            prices.put(pid, price == null ? pid.doubleValue() : price.doubleValue());
        }
        Collections.shuffle(ids);
        List<ProductDetails> list = new ArrayList<>();
        for (int pid : ids) {
            if (list.size() == 3) {
                break;
            }
            try {
                JsonObject inv = scope.collection(SoeSchema.INVENTORIES)
                        .get(DocumentKeys.inventory(pid, warehouseId)).contentAsObject();
                Number qoh = inv.getNumber("quantity_on_hand");
                list.add(new ProductDetails(pid, warehouseId, qoh == null ? 0 : qoh.intValue(), prices.get(pid)));
            } catch (DocumentNotFoundException ignored) {
                // This warehouse does not stock the product.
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
