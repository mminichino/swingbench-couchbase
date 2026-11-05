package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.Counters;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonArray;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.transactions.TransactionGetResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class NewOrderProcess extends OrderEntryProcess {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        loadMetadata(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        Scope scope = soeScope(params);
        long custId = RandomGenerator.randomLong(MIN_CUSTID, MAX_CUSTID);

        logon(scope, custId);
        JsonObject customer = readCustomer(scope, custId);
        getAddressDetails(customer);
        getCardDetails(customer);
        thinkSleep(params);

        int browses = RandomGenerator.randomInteger(1, MAX_BROWSE_CATEGORY);
        List<Integer> categories = new ArrayList<>(browses);
        for (int i = 0; i < browses; i++) {
            categories.add(RandomGenerator.randomInteger(MIN_CATEGORY, MAX_CATEGORY));
        }
        List<ProductDetails> productOrders = browseCategories(scope, categories);
        for (int i = 0; i < browses; i++) {
            thinkSleep(params);
        }

        if (productOrders.isEmpty()) {
            return;
        }

        long orderId = counters(scope).next(Counters.ORDERS_SEQ);
        int warehouseId = RandomGenerator.randomInteger(MIN_WAREHOUSE_ID, MAX_WAREHOUSE_ID);
        int numToBuy = Math.min(productOrders.size(),
                RandomGenerator.randomInteger(MIN_PRODS_TO_BUY, productOrders.size()));
        List<ProductDetails> chosen = productOrders.subList(0, numToBuy);
        Instant now = Instant.now();
        Instant eta = now.plus(3, ChronoUnit.DAYS);
        int deliveryCost = RandomGenerator.randomInteger(MIN_COST_DELIVERY, MAX_COST_DELIVERY);
        int status = RandomGenerator.randomInteger(0, AWAITING_PROCESSING);

        try {
            session.cluster().transactions().run(ctx -> {
                JsonObject order = JsonObject.create()
                        .put("order_id", orderId)
                        .put("order_date", now.toString())
                        .put("customer_id", custId)
                        .put("warehouse_id", warehouseId)
                        .put("delivery_type", "Standard")
                        .put("cost_of_delivery", deliveryCost)
                        .put("wait_till_all_available", "ship_asap")
                        .put("order_mode", "online")
                        .put("order_status", status);

                double total = 0;
                List<JsonObject> items = new ArrayList<>();
                List<InvDelta> inv = new ArrayList<>();
                int line = 0;
                for (ProductDetails pd : chosen) {
                    if (pd.quantityAvailable <= 0) {
                        continue;
                    }
                    double price = pd.price;
                    total += price;
                    items.add(JsonObject.create()
                            .put("order_id", orderId)
                            .put("line_item_id", line)
                            .put("product_id", pd.productID)
                            .put("unit_price", price)
                            .put("quantity", 1)
                            .put("gift_wrap", "None")
                            .put("condition", "New")
                            .put("estimated_delivery", eta.toString()));
                    inv.add(new InvDelta(pd.productID, pd.warehouseID, 1));
                    line++;
                }
                order.put("order_total", total);
                JsonArray lines = JsonArray.create();
                for (JsonObject item : items) {
                    lines.add(item);
                }
                order.put("items", lines);
                if (customer != null) {
                    order.put("cust_first_name", customer.getString("cust_first_name"));
                    order.put("cust_last_name", customer.getString("cust_last_name"));
                }
                ctx.insert(scope.collection(SoeSchema.ORDERS), DocumentKeys.order(orderId), order);

                for (InvDelta d : inv) {
                    String key = DocumentKeys.inventory(d.productId, d.warehouseId);
                    TransactionGetResult gr = ctx.get(scope.collection(SoeSchema.INVENTORIES), key);
                    JsonObject doc = gr.contentAs(JsonObject.class);
                    int qoh = doc.getInt("quantity_on_hand") == null ? 0 : doc.getInt("quantity_on_hand");
                    doc.put("quantity_on_hand", Math.max(0, qoh - d.qty));
                    ctx.replace(gr, doc);
                }
            });
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }

    private record InvDelta(int productId, int warehouseId, int qty) {
    }
}
