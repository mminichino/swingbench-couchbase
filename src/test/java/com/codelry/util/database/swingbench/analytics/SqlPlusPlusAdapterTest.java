package com.codelry.util.database.swingbench.analytics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlPlusPlusAdapterTest {

    @Test
    void rewritesStringInListToArray() {
        String out = SqlPlusPlusAdapter.adapt("WHERE x IN ('A', 'B')");
        assertTrue(out.contains("IN ['A', 'B']"), out);
        assertFalse(out.contains("IN ('A'"), out);
    }

    @Test
    void rewritesSingletonInListToArray() {
        String out = SqlPlusPlusAdapter.adapt("WHERE pr.prod_name IN ('Product 1')");
        assertEquals("WHERE pr.prod_name IN ['Product 1']", out);
    }

    @Test
    void rewritesNumericInListToArray() {
        String out = SqlPlusPlusAdapter.adapt("AND t.calendar_year IN (2020,2021)");
        assertTrue(out.contains("IN [2020,2021]"), out);
    }

    @Test
    void rewritesNotInConstantList() {
        String out = SqlPlusPlusAdapter.adapt("WHERE id NOT IN (1, 2, 3)");
        assertTrue(out.contains("NOT IN [1, 2, 3]"), out);
    }

    @Test
    void leavesInSubqueryUnchanged() {
        String sql = "WHERE s_suppkey IN (SELECT ps_suppkey FROM partsupp WHERE ps_partkey = 1)";
        String out = SqlPlusPlusAdapter.adapt(sql);
        assertTrue(out.contains("IN (SELECT"), out);
        assertFalse(out.contains("IN [SELECT"), out);
    }

    @Test
    void mapsFetchFirstToLimit() {
        String out = SqlPlusPlusAdapter.adapt("SELECT * FROM t FETCH FIRST 10 ROWS ONLY");
        assertTrue(out.contains("LIMIT 10"), out);
        assertFalse(out.toUpperCase().contains("FETCH FIRST"), out);
    }

    @Test
    void stillRewritesNvl() {
        String out = SqlPlusPlusAdapter.adapt("SELECT NVL(a, 0) FROM t");
        assertTrue(out.contains("IFNULL("), out);
    }
}
