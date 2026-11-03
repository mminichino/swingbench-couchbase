package com.codelry.util.database.swingbench.benchmarks.analytics;

import com.codelry.util.database.swingbench.analytics.SqlPlusPlusAdapter;
import com.codelry.util.database.swingbench.analytics.StatementDef;
import com.codelry.util.database.swingbench.analytics.StatementXmlLoader;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.framework.SwingBenchTask;
import com.couchbase.client.java.analytics.AnalyticsOptions;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
// List used for YAML ANALYTICS_TABLES

/**
 * Runs statements from a Swingbench-style statements XML against CBAS.
 * Modes (env STATEMENTS_RUN_MODE): serial_stepped (default), serial_once, random.
 */
public class AnalyticsStatementRunner extends SwingBenchTask {
    private List<StatementDef> statements = List.of();
    private String mode = "serial_stepped";
    private final AtomicInteger cursor = new AtomicInteger();
    private Set<String> tables = Set.of();
    private String scope = "tpch";

    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        try {
            Object modeObj = params.get("STATEMENTS_RUN_MODE");
            if (modeObj != null) {
                mode = modeObj.toString();
            }
            Object scopeObj = params.get(SCOPE);
            if (scopeObj != null) {
                scope = scopeObj.toString();
            }
            Object tablesObj = params.get("ANALYTICS_TABLES");
            if (tablesObj instanceof Set<?> set) {
                //noinspection unchecked
                tables = (Set<String>) set;
            } else if (tablesObj instanceof List<?> list) {
                tables = list.stream().map(Object::toString).collect(java.util.stream.Collectors.toSet());
            }
            String file = stringParam(params, "STATEMENTS_CONFIG_FILE", null);
            if (file != null) {
                Path p = Path.of(file);
                if (!Files.exists(p)) {
                    // try relative to project
                    p = Path.of(file.replace("../", ""));
                }
                if (Files.exists(p)) {
                    statements = StatementXmlLoader.load(p);
                } else {
                    // resource path fallback
                    String resource = file.contains("tpcds") ? "statements/tpcds_statements.xml"
                            : "statements/tpch_queries.xml";
                    statements = StatementXmlLoader.loadResource(resource);
                }
            } else {
                String resource = stringParam(params, "STATEMENTS_RESOURCE", "statements/tpch_queries.xml");
                statements = StatementXmlLoader.loadResource(resource);
            }
            if (statements.isEmpty()) {
                throw new SwingBenchException("No enabled statements loaded");
            }
            System.out.println("Loaded " + statements.size() + " analytics statements (mode=" + mode + ")");
        } catch (SwingBenchException e) {
            throw e;
        } catch (Exception e) {
            throw new SwingBenchException("Failed to load statements", e);
        }
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        if (statements.isEmpty()) {
            throw new SwingBenchException("No statements");
        }
        StatementDef def;
        if ("random".equalsIgnoreCase(mode)) {
            def = statements.get(RandomGenerator.randomInteger(0, statements.size() - 1));
        } else if ("serial_once".equalsIgnoreCase(mode)) {
            int i = cursor.getAndIncrement();
            if (i >= statements.size()) {
                return; // completed cycle
            }
            def = statements.get(i);
        } else {
            // serial_stepped — wrap forever
            int i = Math.floorMod(cursor.getAndIncrement(), statements.size());
            def = statements.get(i);
        }
        runOne(params, def);
    }

    private void runOne(Map<String, Object> params, StatementDef def) throws SwingBenchException {
        CouchbaseSession session = session(params);
        String bucket = session.connectionConfig().bucket;
        String sql = SqlPlusPlusAdapter.adapt(def.sql);
        sql = bindParameters(sql, def);
        // Bound :PARAMn values may create new SQL-92 IN (...) lists — convert after bind
        sql = SqlPlusPlusAdapter.rewriteConstantInLists(sql);
        if (!tables.isEmpty()) {
            sql = SqlPlusPlusAdapter.qualifyTables(sql, bucket, scope, tables);
        }
        try {
            session.cluster().reactive().analyticsQuery(sql, AnalyticsOptions.analyticsOptions())
                    .flatMapMany(r -> r.rowsAsObject())
                    .then()
                    .block();
        } catch (Exception e) {
            throw new SwingBenchException(def.shortName + " failed: " + e.getMessage(), e);
        }
    }

    private static String bindParameters(String sql, StatementDef def) {
        String out = sql;
        for (StatementDef.ParameterDef p : def.parameters) {
            String value;
            if (!p.enumerationValues.isEmpty()) {
                value = RandomGenerator.pick(p.enumerationValues);
            } else if (p.startValue != null && p.endValue != null) {
                value = Integer.toString(RandomGenerator.randomInteger(p.startValue, p.endValue));
            } else {
                value = "1";
            }
            if ("string".equalsIgnoreCase(p.datatype) && p.quoteString) {
                // only quote if placeholder isn't already inside quotes context for identifiers like AGG_FIELD
                if (p.id != null && p.id.contains("AGG")) {
                    // leave unquoted identifier
                } else if (!value.startsWith("'")) {
                    value = "'" + value.replace("'", "''") + "'";
                }
            }
            if (p.id != null) {
                out = out.replace(p.id, value);
            }
        }
        return out;
    }

    private static String stringParam(Map<String, Object> params, String key, String def) {
        Object v = params.get(key);
        return v == null ? def : v.toString();
    }
}
