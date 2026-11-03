package com.codelry.util.database.swingbench.benchmarks.sh;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.framework.SwingBenchTask;
import com.couchbase.client.java.analytics.AnalyticsOptions;
import com.couchbase.client.java.json.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public abstract class SalesHistoryBase extends SwingBenchTask {
    private static final Object LOCK = new Object();
    private static boolean cached;
    protected static List<String> weeks = new ArrayList<>();
    protected static List<String> months = new ArrayList<>();
    protected static List<String> countries = new ArrayList<>();
    protected static List<String> channels = new ArrayList<>();
    protected static List<String> years = new ArrayList<>();
    protected static List<String> products = new ArrayList<>();
    protected static List<String> quarters = new ArrayList<>();

    protected void cacheData(Map<String, Object> params) throws SwingBenchException {
        if (cached) {
            return;
        }
        synchronized (LOCK) {
            if (cached) {
                return;
            }
            try {
                CouchbaseSession session = session(params);
                String bucket = session.connectionConfig().bucket;
                String s = bucket + "`.`" + ShSchema.SCOPE + "`.`";
                // Object-shaped rows (AS v) — Analytics RAW scalars break rowsAsObject()
                years = distinct(session, "SELECT DISTINCT calendar_year AS v FROM `" + s + ShSchema.TIMES + "`");
                weeks = distinct(session, "SELECT DISTINCT calendar_week_number AS v FROM `" + s + ShSchema.TIMES + "`");
                months = distinct(session, "SELECT DISTINCT calendar_month_desc AS v FROM `" + s + ShSchema.TIMES + "`");
                quarters = distinct(session, "SELECT DISTINCT calendar_quarter_desc AS v FROM `" + s + ShSchema.TIMES + "`");
                countries = distinct(session, "SELECT DISTINCT country_iso_code AS v FROM `" + s + ShSchema.COUNTRIES + "`");
                channels = distinct(session, "SELECT DISTINCT channel_desc AS v FROM `" + s + ShSchema.CHANNELS + "`");
                products = distinct(session, "SELECT DISTINCT prod_name AS v FROM `" + s + ShSchema.PRODUCTS + "` LIMIT 500");
                // Fallback seeds if empty (pre-load)
                if (years.isEmpty()) {
                    years = List.of("2020", "2021", "2022", "2023");
                }
                if (months.isEmpty()) {
                    months = List.of("2022-01", "2022-02", "2022-03", "2022-04", "2022-05", "2022-06");
                }
                if (weeks.isEmpty()) {
                    for (int i = 1; i <= 52; i++) {
                        weeks.add(Integer.toString(i));
                    }
                }
                if (quarters.isEmpty()) {
                    quarters = List.of("2022-1", "2022-2", "2022-3", "2022-4");
                }
                if (countries.isEmpty()) {
                    countries = List.of("US", "UK", "DE", "FR", "JP", "AU", "CA", "BR");
                }
                if (channels.isEmpty()) {
                    channels = List.of("Internet", "Partners", "Direct Sales", "Tele Sales");
                }
                if (products.isEmpty()) {
                    products = List.of("Product 1", "Product 2", "Product 3", "Product 4");
                }
                cached = true;
            } catch (Exception e) {
                throw new SwingBenchException("Failed to cache SH dimensions", e);
            }
        }
    }

    private static List<String> distinct(CouchbaseSession session, String stmt) {
        try {
            List<JsonObject> rows = session.cluster().reactive().analyticsQuery(stmt, AnalyticsOptions.analyticsOptions())
                    .flatMapMany(r -> r.rowsAsObject())
                    .collectList()
                    .block();
            List<String> out = new ArrayList<>();
            if (rows != null) {
                for (JsonObject row : rows) {
                    Object v = row.containsKey("v") ? row.get("v") : null;
                    if (v == null && !row.getNames().isEmpty()) {
                        v = row.get(row.getNames().iterator().next());
                    }
                    if (v != null) {
                        out.add(v.toString());
                    }
                }
            }
            return out;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /**
     * Builds an Analytics SQL++ {@code IN} collection literal using array brackets.
     * Analytics requires {@code IN [a, b]} — SQL-92 {@code IN (a, b)} is invalid;
     * a singleton {@code IN ('x')} is treated as string membership and fails with a type error.
     *
     * @param quoteStrings when true, wrap each value in single quotes (string literals)
     */
    protected String inList(int minNom, int maxNom, List<String> data, boolean quoteStrings) {
        if (data == null || data.isEmpty()) {
            throw new IllegalArgumentException("inList requires non-empty data");
        }
        int nof = RandomGenerator.randomInteger(minNom, Math.max(minNom, Math.min(maxNom, data.size())));
        int start = RandomGenerator.randomInteger(0, Math.max(0, data.size() - nof));
        StringBuilder result = new StringBuilder("[");
        boolean first = true;
        for (int i = start; i < start + nof && i < data.size(); i++) {
            if (!first) {
                result.append(',');
            }
            first = false;
            String val = data.get(i).replace("'", "''");
            if (quoteStrings) {
                result.append('\'').append(val).append('\'');
            } else {
                result.append(val);
            }
        }
        if (first) {
            String val = data.get(0).replace("'", "''");
            if (quoteStrings) {
                result.append('\'').append(val).append('\'');
            } else {
                result.append(val);
            }
        }
        return result.append(']').toString();
    }

    /** Convenience: string literals inside Analytics {@code IN [...]} */
    protected String inStringList(int minNom, int maxNom, List<String> data) {
        return inList(minNom, maxNom, data, true);
    }

    /** Convenience: numeric literals inside Analytics {@code IN [...]} */
    protected String inNumericList(int minNom, int maxNom, List<String> data) {
        return inList(minNom, maxNom, data, false);
    }

    protected void runAnalytics(Map<String, Object> params, String sql) throws SwingBenchException {
        try {
            session(params).cluster().reactive().analyticsQuery(sql, AnalyticsOptions.analyticsOptions())
                    .flatMapMany(r -> r.rowsAsObject())
                    .take(1)
                    .then()
                    .block();
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }

    protected String q(String bucket, String collection) {
        return "`" + bucket + "`.`" + ShSchema.SCOPE + "`.`" + collection + "`";
    }
}
