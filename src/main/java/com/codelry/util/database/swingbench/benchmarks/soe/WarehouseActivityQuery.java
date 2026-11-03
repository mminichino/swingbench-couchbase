package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.query.QueryOptions;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

public class WarehouseActivityQuery extends OrderEntryProcess {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        loadMetadata(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        Scope scope = soeScope(params);
        int warehouseId = RandomGenerator.randomInteger(MIN_WAREHOUSE_ID, MAX_WAREHOUSE_ID);
        Instant end = Instant.now();
        Instant start = end.minus(60, ChronoUnit.MINUTES);
        String bucket = session.connectionConfig().bucket;
        // App-side interval emulation: aggregate last 60 minutes in one query (faithful intent)
        String q = "SELECT warehouse_id, COUNT(1) AS number_of_orders, SUM(order_total) AS value_of_orders "
                + "FROM `" + bucket + "`.`" + scope.name() + "`.`" + SoeSchema.ORDERS + "` "
                + "WHERE warehouse_id = $wid AND order_date BETWEEN $start AND $end "
                + "GROUP BY warehouse_id";
        session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create()
                                .put("wid", warehouseId)
                                .put("start", start.toString())
                                .put("end", end.toString())))
                .flatMapMany(r -> r.rowsAsObject())
                .then()
                .block();
    }
}
