package com.codelry.util.database.swingbench.benchmarks.tpcc;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.kv.GetResult;
import com.couchbase.client.java.query.QueryOptions;

import java.util.Map;

public class StockLevelTransaction extends TPCTransaction {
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
        int threshold = clampInt(10, 1, 100);
        int l = 20;

        GetResult d = scope.collection(TpccSchema.DISTRICT).get(DocumentKeys.tpccDistrict(wId, dId));
        int nextOId = d.contentAsObject().getInt("d_next_o_id") == null ? 1
                : d.contentAsObject().getInt("d_next_o_id");
        int low = Math.max(1, nextOId - l);

        String q = "SELECT COUNT(1) AS low_stock FROM `" + session.connectionConfig().bucket + "`.`"
                + scope.name() + "`.`" + TpccSchema.STOCK + "` s "
                + "WHERE s.s_w_id = $w AND s.s_quantity < $th AND s.s_i_id IN ("
                + "SELECT DISTINCT RAW ol.ol_i_id FROM `" + session.connectionConfig().bucket + "`.`"
                + scope.name() + "`.`" + TpccSchema.ORDER_LINE
                + "` ol WHERE ol.ol_w_id=$w AND ol.ol_d_id=$d AND ol.ol_o_id >= $low AND ol.ol_o_id < $high)";
        session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create()
                                .put("w", wId).put("d", dId)
                                .put("th", threshold).put("low", low).put("high", nextOId)))
                .flatMapMany(r -> r.rowsAsObject())
                .then()
                .block();
    }
}
