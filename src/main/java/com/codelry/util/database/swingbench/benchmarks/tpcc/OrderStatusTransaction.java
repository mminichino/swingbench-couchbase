package com.codelry.util.database.swingbench.benchmarks.tpcc;

import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.core.error.DocumentNotFoundException;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonArray;
import com.couchbase.client.java.json.JsonObject;

import java.util.Map;

public class OrderStatusTransaction extends TPCTransaction {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        fetchWarehouseCount(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        Scope scope = tpccScope(params);
        int wId = RandomGenerator.randomInteger(1, maxWarehouseCount);
        int dId = RandomGenerator.randomInteger(1, TpccSchema.DISTRICTS_PER_WAREHOUSE);
        int cId;
        if (RandomGenerator.randomInteger(1, 100) <= 60) {
            String last = randomLastName(RandomGenerator.randomInteger(0, 999));
            cId = customerByLastName(scope, wId, dId, last, RandomGenerator.randomInteger(1, maxCustomerId));
        } else {
            cId = RandomGenerator.randomInteger(1, maxCustomerId);
        }

        JsonObject customer;
        try {
            customer = scope.collection(TpccSchema.CUSTOMER)
                    .get(DocumentKeys.tpccCustomer(wId, dId, cId)).contentAsObject();
        } catch (DocumentNotFoundException e) {
            return;
        }
        Integer oId = customer.getInt("c_last_o_id");
        if (oId == null) {
            return;
        }
        try {
            JsonObject order = scope.collection(TpccSchema.ORDERS)
                    .get(DocumentKeys.tpccOrder(wId, dId, oId)).contentAsObject();
            JsonArray lines = order.getArray("o_lines");
            if (lines != null) {
                for (int i = 0; i < lines.size(); i++) {
                    JsonObject line = lines.getObject(i);
                    line.get("ol_number");
                    line.get("ol_i_id");
                    line.get("ol_amount");
                }
            }
        } catch (DocumentNotFoundException ignored) {
        }
    }
}
