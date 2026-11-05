package com.codelry.util.database.swingbench.benchmarks.tpcc;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonArray;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.transactions.TransactionGetResult;

import java.time.Instant;
import java.util.Map;

public class DeliveryTransaction extends TPCTransaction {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        fetchWarehouseCount(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        Scope scope = tpccScope(params);
        int wId = RandomGenerator.randomInteger(1, maxWarehouseCount);
        int carrierId = RandomGenerator.randomInteger(1, 10);
        Instant now = Instant.now();
        try {
            session.cluster().transactions().run(ctx -> {
                for (int dId = 1; dId <= TpccSchema.DISTRICTS_PER_WAREHOUSE; dId++) {
                    TransactionGetResult headGr;
                    try {
                        headGr = ctx.get(scope.collection(TpccSchema.NEW_ORDER),
                                DocumentKeys.tpccNewOrderHead(wId, dId));
                    } catch (Exception e) {
                        continue;
                    }
                    JsonObject head = headGr.contentAs(JsonObject.class);
                    int oldest = head.getInt("oldest") == null ? 1 : head.getInt("oldest");
                    int next = head.getInt("next") == null ? oldest : head.getInt("next");
                    if (oldest >= next) {
                        continue;
                    }
                    TransactionGetResult oGr;
                    try {
                        oGr = ctx.get(scope.collection(TpccSchema.ORDERS),
                                DocumentKeys.tpccOrder(wId, dId, oldest));
                    } catch (Exception e) {
                        continue;
                    }
                    JsonObject order = oGr.contentAs(JsonObject.class);
                    int cId = order.getInt("o_c_id");
                    order.put("o_carrier_id", carrierId);
                    double sum = 0;
                    JsonArray lines = order.getArray("o_lines");
                    if (lines != null) {
                        for (int n = 0; n < lines.size(); n++) {
                            JsonObject line = lines.getObject(n);
                            line.put("ol_delivery_d", now.toString());
                            sum += line.getNumber("ol_amount") == null ? 0
                                    : line.getNumber("ol_amount").doubleValue();
                        }
                    }
                    ctx.replace(oGr, order);

                    head.put("oldest", oldest + 1);
                    ctx.replace(headGr, head);

                    TransactionGetResult cGr = ctx.get(scope.collection(TpccSchema.CUSTOMER),
                            DocumentKeys.tpccCustomer(wId, dId, cId));
                    JsonObject cust = cGr.contentAs(JsonObject.class);
                    cust.put("c_balance", (cust.getNumber("c_balance") == null ? 0
                            : cust.getNumber("c_balance").doubleValue()) + sum);
                    cust.put("c_delivery_cnt",
                            (cust.getInt("c_delivery_cnt") == null ? 0 : cust.getInt("c_delivery_cnt")) + 1);
                    ctx.replace(cGr, cust);
                }
            });
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }
}
