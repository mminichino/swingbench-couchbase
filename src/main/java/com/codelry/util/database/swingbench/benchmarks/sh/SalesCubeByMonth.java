package com.codelry.util.database.swingbench.benchmarks.sh;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.framework.SwingBenchTask;
import com.couchbase.client.java.analytics.AnalyticsOptions;
import com.couchbase.client.java.json.JsonObject;

import java.util.Map;

/**
 * Sample Sales History analytic via co-located CBAS.
 * Requires Analytics datasets over {@code sh} collections (see shwizard).
 */
public class SalesCubeByMonth extends SwingBenchTask {
    @Override
    public void init(Map<String, Object> params) {
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        String bucket = session.connectionConfig().bucket;
        // Analytics SQL++ — adjust dataset names after shwizard creates them
        String stmt = "SELECT d.calendar_month_desc, SUM(s.amount_sold) AS total "
                + "FROM `" + bucket + "`.`sh`.`sales` s, `" + bucket + "`.`sh`.`times` d "
                + "WHERE s.time_id = d.time_id "
                + "GROUP BY d.calendar_month_desc "
                + "ORDER BY d.calendar_month_desc "
                + "LIMIT 24";
        try {
            session.cluster().reactive().analyticsQuery(stmt, AnalyticsOptions.analyticsOptions())
                    .flatMapMany(r -> r.rowsAsObject())
                    .then()
                    .block();
        } catch (Exception e) {
            throw new SwingBenchException("CBAS query failed — ensure Analytics service and SH datasets exist", e);
        }
    }
}
