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

public class NewOrderTransaction extends TPCTransaction {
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
        int cId = RandomGenerator.randomInteger(1, maxCustomerId);
        int olCnt = RandomGenerator.randomInteger(5, 15);

        try {
            session.cluster().transactions().run(ctx -> {
                TransactionGetResult wGr = ctx.get(scope.collection(TpccSchema.WAREHOUSE),
                        DocumentKeys.tpccWarehouse(wId));
                double wTax = num(wGr.contentAs(JsonObject.class), "w_tax");

                TransactionGetResult dGr = ctx.get(scope.collection(TpccSchema.DISTRICT),
                        DocumentKeys.tpccDistrict(wId, dId));
                JsonObject district = dGr.contentAs(JsonObject.class);
                double dTax = num(district, "d_tax");

                TransactionGetResult headGr = ctx.get(scope.collection(TpccSchema.NEW_ORDER),
                        DocumentKeys.tpccNewOrderHead(wId, dId));
                JsonObject head = headGr.contentAs(JsonObject.class);
                int nextOId = head.getInt("next") == null ? 1 : head.getInt("next");
                int oldest = head.getInt("oldest") == null ? nextOId : head.getInt("oldest");
                head.put("next", nextOId + 1);
                if (oldest >= nextOId) {
                    head.put("oldest", nextOId);
                }
                ctx.replace(headGr, head);
                district.put("d_next_o_id", nextOId + 1);
                ctx.replace(dGr, district);

                TransactionGetResult cGr = ctx.get(scope.collection(TpccSchema.CUSTOMER),
                        DocumentKeys.tpccCustomer(wId, dId, cId));
                JsonObject customer = cGr.contentAs(JsonObject.class);
                double cDiscount = num(customer, "c_discount");
                customer.put("c_last_o_id", nextOId);
                ctx.replace(cGr, customer);

                Instant now = Instant.now();
                int[] allLocal = {1};
                JsonArray lines = JsonArray.create();
                for (int ol = 1; ol <= olCnt; ol++) {
                    int iId = RandomGenerator.randomInteger(1, maxItemId);
                    int supplyWId = wId;
                    if (maxWarehouseCount > 1 && RandomGenerator.randomInteger(1, 100) == 1) {
                        supplyWId = RandomGenerator.randomInteger(1, maxWarehouseCount);
                        if (supplyWId == wId) {
                            supplyWId = (wId % maxWarehouseCount) + 1;
                        }
                        allLocal[0] = 0;
                    }
                    int qty = RandomGenerator.randomInteger(1, 10);

                    TransactionGetResult iGr = ctx.get(scope.collection(TpccSchema.ITEM),
                            DocumentKeys.tpccItem(iId));
                    JsonObject item = iGr.contentAs(JsonObject.class);
                    double iPrice = num(item, "i_price");

                    TransactionGetResult sGr = ctx.get(scope.collection(TpccSchema.STOCK),
                            DocumentKeys.tpccStock(supplyWId, iId));
                    JsonObject stock = sGr.contentAs(JsonObject.class);
                    int sQty = stock.getInt("s_quantity") == null ? 0 : stock.getInt("s_quantity");
                    int newQty = (sQty - qty >= 10) ? sQty - qty : sQty - qty + 91;
                    stock.put("s_quantity", newQty);
                    stock.put("s_ytd", num(stock, "s_ytd") + qty);
                    stock.put("s_order_cnt", (stock.getInt("s_order_cnt") == null ? 0 : stock.getInt("s_order_cnt")) + 1);
                    if (supplyWId != wId) {
                        stock.put("s_remote_cnt",
                                (stock.getInt("s_remote_cnt") == null ? 0 : stock.getInt("s_remote_cnt")) + 1);
                    }
                    ctx.replace(sGr, stock);

                    String distInfo = stock.getString(String.format("s_dist_%02d", dId));
                    if (distInfo == null) {
                        distInfo = "dist";
                    }
                    double olAmount = qty * iPrice;
                    lines.add(JsonObject.create()
                            .put("ol_o_id", nextOId)
                            .put("ol_d_id", dId)
                            .put("ol_w_id", wId)
                            .put("ol_number", ol)
                            .put("ol_i_id", iId)
                            .put("ol_supply_w_id", supplyWId)
                            .putNull("ol_delivery_d")
                            .put("ol_quantity", qty)
                            .put("ol_amount", olAmount)
                            .put("ol_dist_info", distInfo));

                    double ignored = olAmount * (1 + wTax + dTax) * (1 - cDiscount);
                    if (ignored < 0) {
                        throw new IllegalStateException("negative amount");
                    }
                }

                JsonObject order = JsonObject.create()
                        .put("o_id", nextOId)
                        .put("o_d_id", dId)
                        .put("o_w_id", wId)
                        .put("o_c_id", cId)
                        .put("o_entry_d", now.toString())
                        .putNull("o_carrier_id")
                        .put("o_ol_cnt", lines.size())
                        .put("o_all_local", allLocal[0])
                        .put("o_lines", lines);
                ctx.insert(scope.collection(TpccSchema.ORDERS),
                        DocumentKeys.tpccOrder(wId, dId, nextOId), order);
            });
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }

    private static double num(JsonObject o, String field) {
        Number n = o.getNumber(field);
        return n == null ? 0 : n.doubleValue();
    }
}
