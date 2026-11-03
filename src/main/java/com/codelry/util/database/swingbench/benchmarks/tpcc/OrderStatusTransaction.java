package com.codelry.util.database.swingbench.benchmarks.tpcc;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.query.QueryOptions;

import java.util.List;
import java.util.Map;

public class OrderStatusTransaction extends TPCTransaction {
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
        int cId;
        if (RandomGenerator.randomInteger(1, 100) <= 60) {
            String last = randomLastName(RandomGenerator.randomInteger(0, 999));
            String q = "SELECT c_id FROM `" + session.connectionConfig().bucket + "`.`" + scope.name()
                    + "`.`" + TpccSchema.CUSTOMER + "` WHERE c_w_id=$w AND c_d_id=$d AND c_last=$last ORDER BY c_first";
            List<JsonObject> rows = session.cluster().reactive().query(q, QueryOptions.queryOptions()
                            .parameters(JsonObject.create().put("w", wId).put("d", dId).put("last", last)))
                    .flatMapMany(r -> r.rowsAsObject())
                    .collectList().block();
            if (rows == null || rows.isEmpty()) {
                cId = RandomGenerator.randomInteger(1, maxCustomerId);
            } else {
                cId = rows.get((rows.size() - 1) / 2).getInt("c_id");
            }
        } else {
            cId = RandomGenerator.randomInteger(1, maxCustomerId);
        }

        try {
            scope.collection(TpccSchema.CUSTOMER).get(DocumentKeys.tpccCustomer(wId, dId, cId));
        } catch (Exception ignored) {
        }

        String oq = "SELECT o_id FROM `" + session.connectionConfig().bucket + "`.`" + scope.name()
                + "`.`" + TpccSchema.ORDERS + "` WHERE o_w_id=$w AND o_d_id=$d AND o_c_id=$c "
                + "ORDER BY o_id DESC LIMIT 1";
        List<JsonObject> orders = session.cluster().reactive().query(oq, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("w", wId).put("d", dId).put("c", cId)))
                .flatMapMany(r -> r.rowsAsObject())
                .collectList().block();
        if (orders == null || orders.isEmpty()) {
            return;
        }
        int oId = orders.get(0).getInt("o_id");
        String lq = "SELECT ol_number, ol_i_id, ol_amount FROM `" + session.connectionConfig().bucket
                + "`.`" + scope.name() + "`.`" + TpccSchema.ORDER_LINE
                + "` WHERE ol_w_id=$w AND ol_d_id=$d AND ol_o_id=$o ORDER BY ol_number";
        session.cluster().reactive().query(lq, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("w", wId).put("d", dId).put("o", oId)))
                .flatMapMany(r -> r.rowsAsObject())
                .then()
                .block();
    }
}
