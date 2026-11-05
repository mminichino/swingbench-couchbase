package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.CasUpdate;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.core.error.DocumentNotFoundException;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;

import java.util.Map;

public class ProcessOrders extends OrderEntryProcess {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        loadMetadata(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        Scope scope = soeScope(params);
        for (int attempt = 0; attempt < 48; attempt++) {
            long orderId = RandomGenerator.randomLong(MIN_ORDERID, MAX_ORDERID);
            String key = DocumentKeys.order(orderId);
            try {
                JsonObject current = scope.collection(SoeSchema.ORDERS).get(key).contentAsObject();
                int status = current.getInt("order_status") == null ? ORDER_PROCESSED : current.getInt("order_status");
                if (status > AWAITING_PROCESSING) {
                    continue;
                }
                int newStatus = RandomGenerator.randomInteger(AWAITING_PROCESSING + 1, ORDER_PROCESSED);
                boolean[] updated = {false};
                CasUpdate.update(scope.collection(SoeSchema.ORDERS), key, order -> {
                    int now = order.getInt("order_status") == null ? ORDER_PROCESSED : order.getInt("order_status");
                    if (now <= AWAITING_PROCESSING) {
                        order.put("order_status", newStatus);
                        updated[0] = true;
                    }
                });
                if (updated[0]) {
                    return;
                }
            } catch (DocumentNotFoundException ignored) {
                // Sparse runtime ids are outside the loaded range; try another loaded id.
            }
        }
        throw new SwingBenchException("No orders awaiting processing");
    }
}
