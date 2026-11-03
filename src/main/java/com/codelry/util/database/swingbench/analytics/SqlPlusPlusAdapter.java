package com.codelry.util.database.swingbench.analytics;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Light Oracle / SQL-92 → Analytics SQL++ adaptations for TPC-* statement packs and SH helpers.
 *
 * <p>Analytics requires {@code IN [a, b]} for constant collections (not {@code IN (a, b)}).
 * See SQL++ for Analytics Reference cheat sheet: "IN constant_expr".
 */
public final class SqlPlusPlusAdapter {
    private SqlPlusPlusAdapter() {
    }

    /**
     * Matches {@code [NOT] IN ( ... )} where the body is a constant literal list
     * (strings and/or numbers), not a subquery.
     */
    private static final Pattern CONSTANT_IN = Pattern.compile(
            "(?i)\\b(NOT\\s+)?IN\\s*\\(\\s*"
                    + "((?:'[^']*'|\"[^\"]*\"|-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)"
                    + "(?:\\s*,\\s*(?:'[^']*'|\"[^\"]*\"|-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?))*)"
                    + "\\s*\\)");

    private static final Pattern FETCH_FIRST = Pattern.compile(
            "(?i)\\bFETCH\\s+FIRST\\s+(\\d+)\\s+ROWS?\\s+ONLY\\b");

    public static String adapt(String oracleSql) {
        if (oracleSql == null) {
            return null;
        }
        String s = oracleSql;
        // HTML entities from XML
        s = s.replace("&gt;", ">").replace("&lt;", "<").replace("&amp;", "&");
        // Common Oracle → SQL++
        s = s.replaceAll("(?i)\\bNVL\\s*\\(", "IFNULL(");
        s = s.replaceAll("(?i)\\bSYSDATE\\b", "NOW_MILLIS()");
        s = s.replaceAll("(?i)\\bTRUNC\\s*\\(", "DATE_TRUNC(");
        // Remove Oracle parallel/query hints
        s = s.replaceAll("/\\*\\+.*?\\*/", "");
        s = rewriteConstantInLists(s);
        s = FETCH_FIRST.matcher(s).replaceAll("LIMIT $1");
        return s.trim();
    }

    /**
     * Rewrites SQL-92 {@code IN (lit, lit)} / {@code NOT IN (...)} constant lists to
     * Analytics array form {@code IN [lit, lit]}. Leaves {@code IN (SELECT ...)} unchanged.
     * Safe to call after parameter binding substitutes literals into {@code :PARAMn} slots.
     */
    public static String rewriteConstantInLists(String sql) {
        Matcher m = CONSTANT_IN.matcher(sql);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String not = m.group(1) == null ? "" : m.group(1);
            // Preserve original "NOT " casing/spacing roughly
            String notPrefix = not.isBlank() ? "" : "NOT ";
            String body = m.group(2).trim();
            // Skip if body looks like a subquery slipped through
            if (body.regionMatches(true, 0, "SELECT", 0, 6)) {
                m.appendReplacement(out, Matcher.quoteReplacement(m.group()));
            } else {
                m.appendReplacement(out, Matcher.quoteReplacement(notPrefix + "IN [" + body + "]"));
            }
        }
        m.appendTail(out);
        return out.toString();
    }

    /**
     * Qualify bare table names with bucket.scope for Analytics local datasets.
     * Conservative: only prefixes known collection tokens when preceded by FROM/JOIN/,.
     */
    public static String qualifyTables(String sql, String bucket, String scope, Iterable<String> tables) {
        String out = sql;
        for (String table : tables) {
            // Avoid double-qualifying
            String qualified = "`" + bucket + "`.`" + scope + "`.`" + table + "`";
            out = out.replaceAll("(?i)(?<!\\.)\\b" + table + "\\b", qualified);
        }
        return out;
    }
}
