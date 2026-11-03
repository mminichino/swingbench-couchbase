package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.query.QueryOptions;
import com.couchbase.client.java.transactions.TransactionGetResult;

import java.util.List;
import java.util.Map;

public class ProcessOrders extends OrderEntryProcess {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        loadMetadata(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        Scope scope = soeScope(params);
        String bucket = session.connectionConfig().bucket;
        String q = "SELECT o.order_id FROM `" + bucket + "`.`" + scope.name() + "`.`" + SoeSchema.ORDERS
                + "` o WHERE o.order_status <= 4 LIMIT 10";
        List<JsonObject> rows = session.cluster().reactive().query(q, QueryOptions.queryOptions())
                .flatMapMany(r -> r.rowsAsObject())
                .collectList()
                .block();
        if (rows == null || rows.isEmpty()) {
            throw new SwingBenchException("No orders awaiting processing");
        }
        long orderId = rows.get(0).getNumber("order_id").longValue();
        int newStatus = RandomGenerator.randomInteger(AWAITING_PROCESSING + 1, ORDER_PROCESSED);
        try {
            session.cluster().transactions().run(ctx -> {
                TransactionGetResult gr = ctx.get(scope.collection(SoeSchema.ORDERS), DocumentKeys.order(orderId));
                JsonObject order = gr.contentAs(JsonObject.class);
                order.put("order_status", newStatus);
                ctx.replace(gr, order);
            });
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }
}
