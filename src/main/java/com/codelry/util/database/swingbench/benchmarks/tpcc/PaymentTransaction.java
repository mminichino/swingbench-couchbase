package com.codelry.util.database.swingbench.benchmarks.tpcc;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.transactions.TransactionGetResult;

import java.time.Instant;
import java.util.Map;

public class PaymentTransaction extends TPCTransaction {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        fetchWarehouseCount(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        Scope scope = tpccScope(params);
        int wId = RandomGenerator.randomInteger(1, maxWarehouseCount);
        int dId = RandomGenerator.randomInteger(1, TpccSchema.DISTRICTS_PER_WAREHOUSE);
        double hAmount = Math.round(RandomGenerator.randomDouble(1.0, 5000.0) * 100.0) / 100.0;

        int cWId = wId;
        int cDId = dId;
        if (RandomGenerator.randomInteger(1, 100) > 85 && maxWarehouseCount > 1) {
            cWId = RandomGenerator.randomInteger(1, maxWarehouseCount);
            cDId = RandomGenerator.randomInteger(1, TpccSchema.DISTRICTS_PER_WAREHOUSE);
        }

        final int customerId;
        if (RandomGenerator.randomInteger(1, 100) <= 60) {
            String last = randomLastName(RandomGenerator.randomInteger(0, 999));
            customerId = customerByLastName(scope, cWId, cDId, last,
                    RandomGenerator.randomInteger(1, maxCustomerId));
        } else {
            customerId = RandomGenerator.randomInteger(1, maxCustomerId);
        }

        int finalCWId = cWId;
        int finalCDId = cDId;
        try {
            session.cluster().transactions().run(ctx -> {
                TransactionGetResult wGr = ctx.get(scope.collection(TpccSchema.WAREHOUSE),
                        DocumentKeys.tpccWarehouse(wId));
                JsonObject wh = wGr.contentAs(JsonObject.class);
                wh.put("w_ytd", num(wh, "w_ytd") + hAmount);
                String wName = wh.getString("w_name");
                ctx.replace(wGr, wh);

                TransactionGetResult dGr = ctx.get(scope.collection(TpccSchema.DISTRICT),
                        DocumentKeys.tpccDistrict(wId, dId));
                JsonObject dist = dGr.contentAs(JsonObject.class);
                dist.put("d_ytd", num(dist, "d_ytd") + hAmount);
                String dName = dist.getString("d_name");
                ctx.replace(dGr, dist);

                TransactionGetResult cGr = ctx.get(scope.collection(TpccSchema.CUSTOMER),
                        DocumentKeys.tpccCustomer(finalCWId, finalCDId, customerId));
                JsonObject cust = cGr.contentAs(JsonObject.class);
                cust.put("c_balance", num(cust, "c_balance") - hAmount);
                cust.put("c_ytd_payment", num(cust, "c_ytd_payment") + hAmount);
                cust.put("c_payment_cnt", (cust.getInt("c_payment_cnt") == null ? 0 : cust.getInt("c_payment_cnt")) + 1);
                String credit = cust.getString("c_credit");
                if (credit != null && credit.startsWith("BC")) {
                    String data = "|" + customerId + " " + finalCDId + " " + finalCWId + " " + dId + " "
                            + wId + " " + hAmount + "|" + nullToEmpty(cust.getString("c_data"));
                    if (data.length() > 500) {
                        data = data.substring(0, 500);
                    }
                    cust.put("c_data", data);
                }
                ctx.replace(cGr, cust);

                JsonObject hist = JsonObject.create()
                        .put("h_c_id", customerId)
                        .put("h_c_d_id", finalCDId)
                        .put("h_c_w_id", finalCWId)
                        .put("h_d_id", dId)
                        .put("h_w_id", wId)
                        .put("h_date", Instant.now().toString())
                        .put("h_amount", hAmount)
                        .put("h_data", nullToEmpty(wName) + " " + nullToEmpty(dName));
                ctx.insert(scope.collection(TpccSchema.HISTORY), DocumentKeys.tpccHistory(), hist);
            });
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }

    private static double num(JsonObject o, String f) {
        Number n = o.getNumber(f);
        return n == null ? 0 : n.doubleValue();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
