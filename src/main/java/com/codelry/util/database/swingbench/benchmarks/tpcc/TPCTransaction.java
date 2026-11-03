package com.codelry.util.database.swingbench.benchmarks.tpcc;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.framework.SwingBenchTask;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.query.QueryOptions;
import com.couchbase.client.java.query.QueryScanConsistency;

import java.util.Map;

public abstract class TPCTransaction extends SwingBenchTask {
    private static final Object LOCK = new Object();
    protected static volatile int maxWarehouseCount = 0;
    protected static volatile int maxCustomerId = TpccSchema.CUSTOMERS_PER_DISTRICT;
    protected static volatile int maxItemId = 1000;

    private static final String[] SYLLABLES = {
            "BAR", "OUT", "ABE", "PRI", "PRES", "ESE", "ANTI", "CALY", "ATN", "EING"
    };

    protected Scope tpccScope(Map<String, Object> params) {
        CouchbaseSession session = session(params);
        String scopeName = (String) params.getOrDefault(SCOPE, TpccSchema.SCOPE);
        if (scopeName == null || scopeName.isBlank()) {
            scopeName = TpccSchema.SCOPE;
        }
        return session.scope(scopeName);
    }

    protected void fetchWarehouseCount(Map<String, Object> params) throws SwingBenchException {
        if (maxWarehouseCount > 0) {
            return;
        }
        synchronized (LOCK) {
            if (maxWarehouseCount > 0) {
                return;
            }
            try {
                CouchbaseSession session = session(params);
                Scope scope = tpccScope(params);
                String q = "SELECT COUNT(1) AS c FROM `" + session.connectionConfig().bucket + "`.`"
                        + scope.name() + "`.`" + TpccSchema.WAREHOUSE + "`";
                JsonObject row = session.cluster().query(q, QueryOptions.queryOptions()
                                .scanConsistency(QueryScanConsistency.REQUEST_PLUS))
                        .rowsAsObject().get(0);
                Number c = row.getNumber("c");
                maxWarehouseCount = Math.max(1, c == null ? 1 : c.intValue());

                String cq = "SELECT MAX(c_id) AS mx FROM `" + session.connectionConfig().bucket + "`.`"
                        + scope.name() + "`.`" + TpccSchema.CUSTOMER + "`";
                JsonObject crow = session.cluster().query(cq, QueryOptions.queryOptions()
                                .scanConsistency(QueryScanConsistency.REQUEST_PLUS))
                        .rowsAsObject().get(0);
                Number mx = crow.getNumber("mx");
                maxCustomerId = Math.max(1, mx == null ? TpccSchema.CUSTOMERS_PER_DISTRICT : mx.intValue());

                String iq = "SELECT MAX(i_id) AS mx FROM `" + session.connectionConfig().bucket + "`.`"
                        + scope.name() + "`.`" + TpccSchema.ITEM + "`";
                JsonObject irow = session.cluster().query(iq, QueryOptions.queryOptions()
                                .scanConsistency(QueryScanConsistency.REQUEST_PLUS))
                        .rowsAsObject().get(0);
                Number imx = irow.getNumber("mx");
                maxItemId = Math.max(1, imx == null ? 1000 : imx.intValue());
            } catch (Exception e) {
                throw new SwingBenchException("Unable to count warehouses", e);
            }
        }
    }

    protected static String randomLastName(int num) {
        int n = Math.floorMod(num, 1000);
        return SYLLABLES[n / 100] + SYLLABLES[(n / 10) % 10] + SYLLABLES[n % 10];
    }

    protected static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
