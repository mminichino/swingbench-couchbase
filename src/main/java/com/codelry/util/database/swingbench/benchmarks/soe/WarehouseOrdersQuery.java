package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.query.QueryOptions;

import java.util.Map;

public class WarehouseOrdersQuery extends OrderEntryProcess {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        loadMetadata(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        Scope scope = soeScope(params);
        int warehouseId = RandomGenerator.randomInteger(MIN_WAREHOUSE_ID, MAX_WAREHOUSE_ID);
        String bucket = session.connectionConfig().bucket;
        // Emulate CUBE with UNION ALL of grouping sets
        String q = "SELECT order_mode, warehouse_id, SUM(order_total) AS total, COUNT(1) AS cnt FROM `"
                + bucket + "`.`" + scope.name() + "`.`" + SoeSchema.ORDERS
                + "` WHERE warehouse_id = $wid GROUP BY order_mode, warehouse_id "
                + "UNION ALL "
                + "SELECT order_mode, NULL AS warehouse_id, SUM(order_total), COUNT(1) FROM `"
                + bucket + "`.`" + scope.name() + "`.`" + SoeSchema.ORDERS
                + "` WHERE warehouse_id = $wid GROUP BY order_mode "
                + "UNION ALL "
                + "SELECT NULL AS order_mode, warehouse_id, SUM(order_total), COUNT(1) FROM `"
                + bucket + "`.`" + scope.name() + "`.`" + SoeSchema.ORDERS
                + "` WHERE warehouse_id = $wid GROUP BY warehouse_id "
                + "UNION ALL "
                + "SELECT NULL, NULL, SUM(order_total), COUNT(1) FROM `"
                + bucket + "`.`" + scope.name() + "`.`" + SoeSchema.ORDERS
                + "` WHERE warehouse_id = $wid";
        session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("wid", warehouseId)))
                .flatMapMany(r -> r.rowsAsObject())
                .then()
                .block();
    }
}
