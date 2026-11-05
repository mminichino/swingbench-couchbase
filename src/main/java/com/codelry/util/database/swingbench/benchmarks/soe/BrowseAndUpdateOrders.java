package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.CasUpdate;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonArray;
import com.couchbase.client.java.json.JsonObject;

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
        JsonObject customer = readCustomer(scope, custId);
        getAddressDetails(customer);
        List<Long> orders = getOrdersByCustomer(session, scope, custId);
        if (orders.isEmpty()) {
            return;
        }
        long orderId = RandomGenerator.pick(orders);
        JsonObject order = scope.collection(SoeSchema.ORDERS).get(DocumentKeys.order(orderId)).contentAsObject();
        JsonArray items = order.getArray("items");
        if (items == null || items.isEmpty()) {
            return;
        }
        JsonObject first = items.getObject(0);
        int lineId = first.getInt("line_item_id") == null ? 0 : first.getInt("line_item_id");
        double unitPrice = first.getNumber("unit_price") == null ? 0 : first.getNumber("unit_price").doubleValue();

        try {
            CasUpdate.update(scope.collection(SoeSchema.ORDERS), DocumentKeys.order(orderId), current -> {
                JsonArray lines = current.getArray("items");
                if (lines == null) {
                    return;
                }
                for (int i = 0; i < lines.size(); i++) {
                    JsonObject line = lines.getObject(i);
                    int id = line.getInt("line_item_id") == null ? 0 : line.getInt("line_item_id");
                    if (id == lineId) {
                        int qty = line.getInt("quantity") == null ? 0 : line.getInt("quantity");
                        line.put("quantity", qty + 1);
                        break;
                    }
                }
                double total = current.getNumber("order_total") == null ? 0
                        : current.getNumber("order_total").doubleValue();
                current.put("order_total", total + unitPrice);
            });
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }
}
