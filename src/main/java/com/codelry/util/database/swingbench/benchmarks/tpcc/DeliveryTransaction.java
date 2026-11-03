package com.codelry.util.database.swingbench.benchmarks.tpcc;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.query.QueryOptions;
import com.couchbase.client.java.transactions.TransactionGetResult;

import java.time.Instant;
import java.util.List;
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
            // Single transaction covering all 10 districts (Swingbench style)
            session.cluster().transactions().run(ctx -> {
                for (int dId = 1; dId <= TpccSchema.DISTRICTS_PER_WAREHOUSE; dId++) {
                    String q = "SELECT no_o_id FROM `" + session.connectionConfig().bucket + "`.`"
                            + scope.name() + "`.`" + TpccSchema.NEW_ORDER
                            + "` WHERE no_w_id=$w AND no_d_id=$d ORDER BY no_o_id LIMIT 1";
                    List<JsonObject> rows = session.cluster().query(q, QueryOptions.queryOptions()
                                    .parameters(JsonObject.create().put("w", wId).put("d", dId)))
                            .rowsAsObject();
                    if (rows.isEmpty()) {
                        continue;
                    }
                    int oId = rows.get(0).getInt("no_o_id");
                    TransactionGetResult noGr;
                    try {
                        noGr = ctx.get(scope.collection(TpccSchema.NEW_ORDER),
                                DocumentKeys.tpccNewOrder(wId, dId, oId));
                    } catch (Exception e) {
                        continue;
                    }
                    ctx.remove(noGr);

                    TransactionGetResult oGr = ctx.get(scope.collection(TpccSchema.ORDERS),
                            DocumentKeys.tpccOrder(wId, dId, oId));
                    JsonObject order = oGr.contentAs(JsonObject.class);
                    int cId = order.getInt("o_c_id");
                    order.put("o_carrier_id", carrierId);
                    ctx.replace(oGr, order);

                    double sum = 0;
                    int lines = order.getInt("o_ol_cnt") == null ? 15 : order.getInt("o_ol_cnt");
                    for (int n = 1; n <= lines; n++) {
                        try {
                            TransactionGetResult olGr = ctx.get(scope.collection(TpccSchema.ORDER_LINE),
                                    DocumentKeys.tpccOrderLine(wId, dId, oId, n));
                            JsonObject ol = olGr.contentAs(JsonObject.class);
                            ol.put("ol_delivery_d", now.toString());
                            sum += ol.getNumber("ol_amount") == null ? 0
                                    : ol.getNumber("ol_amount").doubleValue();
                            ctx.replace(olGr, ol);
                        } catch (Exception ignored) {
                        }
                    }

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
