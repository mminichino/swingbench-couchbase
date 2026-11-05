package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import java.util.Map;

public class SalesRepsOrdersQuery extends OrderEntryProcess {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        loadMetadata(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        Scope scope = soeScope(params);
        int salesRepId = RandomGenerator.randomInteger(1, 1000);
        String bucket = session.connectionConfig().bucket;
        String q = "SELECT order_total, sales_rep_id, order_date, cust_first_name, cust_last_name "
                + "FROM `" + bucket + "`.`" + scope.name() + "`.`" + SoeSchema.ORDERS + "` "
                + "WHERE sales_rep_id = $sid "
                + "ORDER BY order_total DESC LIMIT 10";
        session.cluster().reactive().query(q, CouchbaseSession.queryOptions()
                        .parameters(JsonObject.create().put("sid", salesRepId)))
                .flatMapMany(r -> r.rowsAsObject())
                .take(1)
                .then()
                .block();
    }
}
