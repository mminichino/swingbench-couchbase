package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.query.QueryOptions;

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
        String q = "SELECT o.order_total, o.sales_rep_id, o.order_date, c.cust_first_name, c.cust_last_name "
                + "FROM `" + bucket + "`.`" + scope.name() + "`.`" + SoeSchema.ORDERS + "` o "
                + "JOIN `" + bucket + "`.`" + scope.name() + "`.`" + SoeSchema.CUSTOMERS + "` c "
                + "ON o.customer_id = c.customer_id "
                + "WHERE o.sales_rep_id = $sid "
                + "ORDER BY o.order_total DESC LIMIT 10";
        session.cluster().reactive().query(q, QueryOptions.queryOptions()
                        .parameters(JsonObject.create().put("sid", salesRepId)))
                .flatMapMany(r -> r.rowsAsObject())
                .take(1)
                .then()
                .block();
    }
}
