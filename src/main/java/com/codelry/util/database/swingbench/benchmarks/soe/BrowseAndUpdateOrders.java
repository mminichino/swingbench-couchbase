package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.query.QueryOptions;
import com.couchbase.client.java.transactions.TransactionGetResult;

import java.util.List;
import java.util.Map;

public class BrowseAndUpdateOrders extends OrderEntryProcess {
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
        getCustomerDetails(scope, custId);
        getAddressDetails(session, scope, custId);
        List<Long> orders = getOrdersByCustomer(session, scope, custId);
        if (orders.isEmpty()) {
            return;
        }
        long orderId = RandomGenerator.pick(orders);
        String q = "SELECT line_item_id, unit_price FROM `" + session.connectionConfig().bucket
                + "`.`" + scope.name() + "`.`" + SoeSchema.ORDER_ITEMS
                + "` WHERE order_id = $oid LIMIT 4";
        List<JsonObject> items = session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("oid", orderId)))
                .flatMapMany(r -> r.rowsAsObject())
                .collectList()
                .block();
        if (items == null || items.isEmpty()) {
            return;
        }
        JsonObject first = items.get(0);
        int lineId = first.getInt("line_item_id") == null ? 0 : first.getInt("line_item_id");
        double unitPrice = first.getNumber("unit_price") == null ? 0 : first.getNumber("unit_price").doubleValue();

        try {
            session.cluster().transactions().run(ctx -> {
                TransactionGetResult itemGr = ctx.get(scope.collection(SoeSchema.ORDER_ITEMS),
                        DocumentKeys.orderItem(orderId, lineId));
                JsonObject item = itemGr.contentAs(JsonObject.class);
                int qty = item.getInt("quantity") == null ? 0 : item.getInt("quantity");
                item.put("quantity", qty + 1);
                ctx.replace(itemGr, item);

                // Intended Swingbench behavior (upstream missed execute on this update)
                TransactionGetResult ordGr = ctx.get(scope.collection(SoeSchema.ORDERS),
                        DocumentKeys.order(orderId));
                JsonObject order = ordGr.contentAs(JsonObject.class);
                double total = order.getNumber("order_total") == null ? 0
                        : order.getNumber("order_total").doubleValue();
                order.put("order_total", total + unitPrice);
                ctx.replace(ordGr, order);
            });
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }
}
