package com.codelry.util.database.swingbench.benchmarks.sh;

import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;

import java.util.Map;

/** Concrete SH analytic transactions (CBAS). */
public final class ShQueries {
    private ShQueries() {
    }

    public static class SalesRollupByMonth extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String sql = "SELECT ch.channel_desc, t.calendar_month_desc, co.country_iso_code, SUM(s.amount_sold) AS sales "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.CUSTOMERS) + " cu, "
                    + q(b, ShSchema.TIMES) + " t, " + q(b, ShSchema.CHANNELS) + " ch, " + q(b, ShSchema.COUNTRIES) + " co "
                    + "WHERE s.time_id = t.time_id AND s.cust_id = cu.cust_id AND cu.country_id = co.country_id "
                    + "AND s.channel_id = ch.channel_id "
                    + "AND ch.channel_desc IN " + inStringList(1, 3, channels) + " "
                    + "AND t.calendar_month_desc IN " + inStringList(2, 6, months) + " "
                    + "AND co.country_iso_code IN " + inStringList(1, 4, countries) + " "
                    + "GROUP BY ch.channel_desc, t.calendar_month_desc, co.country_iso_code";
            runAnalytics(p, sql);
        }
    }

    public static class SalesRollupByWeek extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String year = RandomGenerator.pick(years);
            String sql = "SELECT ch.channel_desc, t.calendar_week_number, co.country_iso_code, SUM(s.amount_sold) AS sales "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.CUSTOMERS) + " cu, "
                    + q(b, ShSchema.TIMES) + " t, " + q(b, ShSchema.CHANNELS) + " ch, " + q(b, ShSchema.COUNTRIES) + " co "
                    + "WHERE s.time_id = t.time_id AND s.cust_id = cu.cust_id AND cu.country_id = co.country_id "
                    + "AND s.channel_id = ch.channel_id "
                    + "AND ch.channel_desc IN " + inStringList(1, 3, channels) + " "
                    + "AND t.calendar_year = " + year + " "
                    + "AND t.calendar_week_number IN " + inNumericList(2, 3, weeks) + " "
                    + "AND co.country_iso_code IN " + inStringList(1, 4, countries) + " "
                    + "GROUP BY ch.channel_desc, t.calendar_week_number, co.country_iso_code";
            runAnalytics(p, sql);
        }
    }

    public static class SalesCubeByMonth extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            // Emulate CUBE via base grouping (Analytics may lack CUBE)
            new SalesRollupByMonth().execute(p);
        }
    }

    public static class SalesCubeByWeek extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            new SalesRollupByWeek().execute(p);
        }
    }

    public static class ProductSalesRollupCube extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String sql = "SELECT t.calendar_year, t.calendar_quarter_number, t.calendar_month_number, SUM(s.amount_sold) AS sales "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.TIMES) + " t, "
                    + q(b, ShSchema.PRODUCTS) + " pr, " + q(b, ShSchema.CUSTOMERS) + " cu, " + q(b, ShSchema.COUNTRIES) + " co "
                    + "WHERE s.time_id = t.time_id AND s.prod_id = pr.prod_id AND s.cust_id = cu.cust_id "
                    + "AND cu.country_id = co.country_id "
                    + "AND pr.prod_name IN " + inStringList(1, 2, products) + " "
                    + "AND co.country_iso_code = '" + RandomGenerator.pick(countries).replace("'", "''") + "' "
                    + "AND t.calendar_year = " + RandomGenerator.pick(years) + " "
                    + "GROUP BY t.calendar_year, t.calendar_quarter_number, t.calendar_month_number";
            runAnalytics(p, sql);
        }
    }

    public static class ProductMonthlySalesRollupCube extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String sql = "SELECT t.calendar_year, t.calendar_week_number, pr.prod_name, SUM(s.amount_sold) AS sales "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.TIMES) + " t, "
                    + q(b, ShSchema.PRODUCTS) + " pr, " + q(b, ShSchema.CUSTOMERS) + " cu, " + q(b, ShSchema.COUNTRIES) + " co "
                    + "WHERE s.time_id = t.time_id AND s.prod_id = pr.prod_id AND s.cust_id = cu.cust_id "
                    + "AND cu.country_id = co.country_id "
                    + "AND pr.prod_name IN " + inStringList(2, 2, products) + " "
                    + "AND co.country_iso_code = '" + RandomGenerator.pick(countries).replace("'", "''") + "' "
                    + "AND t.calendar_month_desc = '" + RandomGenerator.pick(months).replace("'", "''") + "' "
                    + "AND t.calendar_year = " + RandomGenerator.pick(years) + " "
                    + "GROUP BY t.calendar_year, t.calendar_week_number, pr.prod_name";
            runAnalytics(p, sql);
        }
    }

    public static class SalesMovingAverage extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String sql = "SELECT t.time_id, SUM(s.amount_sold) AS sales "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.TIMES) + " t "
                    + "WHERE s.time_id = t.time_id "
                    + "AND t.calendar_month_desc IN " + inStringList(2, 4, months) + " "
                    + "GROUP BY t.time_id ORDER BY t.time_id";
            runAnalytics(p, sql);
        }
    }

    public static class PeriodToPeriodComparison extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            int minWeek = RandomGenerator.randomInteger(1, 48);
            String y1 = RandomGenerator.pick(years);
            String y2 = RandomGenerator.pick(years);
            String sql = "SELECT pr.prod_name, t.calendar_year, t.calendar_week_number, SUM(s.amount_sold) AS sales "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.TIMES) + " t, " + q(b, ShSchema.PRODUCTS) + " pr "
                    + "WHERE s.time_id = t.time_id AND s.prod_id = pr.prod_id "
                    + "AND pr.prod_name IN " + inStringList(1, 1, products) + " "
                    + "AND t.calendar_year IN [" + y1 + "," + y2 + "] "
                    + "AND t.calendar_week_number BETWEEN " + minWeek + " AND " + (minWeek + 4) + " "
                    + "GROUP BY pr.prod_name, t.calendar_year, t.calendar_week_number";
            runAnalytics(p, sql);
        }
    }

    public static class WeekToWeekComparison extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            int week = RandomGenerator.randomInteger(1, 51);
            String y1 = RandomGenerator.pick(years);
            String y2 = RandomGenerator.pick(years);
            String sql = "SELECT pr.prod_name, t.calendar_year, t.calendar_week_number, SUM(s.amount_sold) AS sales "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.TIMES) + " t, " + q(b, ShSchema.PRODUCTS) + " pr "
                    + "WHERE s.time_id = t.time_id AND s.prod_id = pr.prod_id "
                    + "AND pr.prod_name IN " + inStringList(1, 1, products) + " "
                    + "AND t.calendar_year IN [" + y1 + "," + y2 + "] "
                    + "AND t.calendar_week_number = " + week + " "
                    + "GROUP BY pr.prod_name, t.calendar_year, t.calendar_week_number";
            runAnalytics(p, sql);
        }
    }

    public static class SalesByCountryForGivenYear extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String sql = "SELECT SUM(s.quantity_sold * pr.prod_list_price) AS revenue, co.country_name, t.calendar_year "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.CUSTOMERS) + " cu, "
                    + q(b, ShSchema.COUNTRIES) + " co, " + q(b, ShSchema.PRODUCTS) + " pr, " + q(b, ShSchema.TIMES) + " t "
                    + "WHERE s.cust_id = cu.cust_id AND s.prod_id = pr.prod_id AND cu.country_id = co.country_id "
                    + "AND s.time_id = t.time_id AND t.calendar_year = " + RandomGenerator.pick(years) + " "
                    + "GROUP BY co.country_name, t.calendar_year";
            runAnalytics(p, sql);
        }
    }

    public static class SalesByQuarterCountry extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String sql = "SELECT SUM(s.amount_sold) AS sales, t.calendar_month_desc, t.calendar_week_number, co.country_name "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.TIMES) + " t, "
                    + q(b, ShSchema.COUNTRIES) + " co, " + q(b, ShSchema.CUSTOMERS) + " cu "
                    + "WHERE s.time_id = t.time_id AND cu.country_id = co.country_id AND s.cust_id = cu.cust_id "
                    + "AND t.calendar_month_desc = '" + RandomGenerator.pick(months).replace("'", "''") + "' "
                    + "AND co.country_iso_code = '" + RandomGenerator.pick(countries).replace("'", "''") + "' "
                    + "GROUP BY t.calendar_month_desc, t.calendar_week_number, co.country_name";
            runAnalytics(p, sql);
        }
    }

    public static class SalesByWeekCountry extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String sql = "SELECT SUM(s.amount_sold) AS sales, t.calendar_year, t.calendar_week_number, co.country_name "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.TIMES) + " t, "
                    + q(b, ShSchema.COUNTRIES) + " co, " + q(b, ShSchema.CUSTOMERS) + " cu "
                    + "WHERE s.time_id = t.time_id AND cu.country_id = co.country_id AND s.cust_id = cu.cust_id "
                    + "AND t.calendar_week_number = " + RandomGenerator.pick(weeks) + " "
                    + "AND t.calendar_year = " + RandomGenerator.pick(years) + " "
                    + "AND co.country_iso_code = '" + RandomGenerator.pick(countries).replace("'", "''") + "' "
                    + "GROUP BY t.calendar_year, t.calendar_week_number, co.country_name";
            runAnalytics(p, sql);
        }
    }

    public static class TopSalesWithinQuarter extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String sql = "SELECT t.calendar_quarter_desc, cu.cust_first_name, cu.cust_last_name, cu.cust_id, "
                    + "SUM(s.amount_sold) AS sales "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.CUSTOMERS) + " cu, " + q(b, ShSchema.TIMES) + " t "
                    + "WHERE s.cust_id = cu.cust_id AND t.time_id = s.time_id "
                    + "AND t.calendar_quarter_desc = '" + RandomGenerator.pick(quarters).replace("'", "''") + "' "
                    + "GROUP BY t.calendar_quarter_desc, cu.cust_first_name, cu.cust_last_name, cu.cust_id "
                    + "ORDER BY sales DESC LIMIT 15";
            runAnalytics(p, sql);
        }
    }

    public static class TopSalesWithinWeek extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            String sql = "SELECT t.calendar_week_number, cu.cust_first_name, cu.cust_last_name, cu.cust_id, "
                    + "SUM(s.amount_sold) AS sales "
                    + "FROM " + q(b, ShSchema.SALES) + " s, " + q(b, ShSchema.CUSTOMERS) + " cu, " + q(b, ShSchema.TIMES) + " t "
                    + "WHERE s.cust_id = cu.cust_id AND t.time_id = s.time_id "
                    + "AND t.calendar_week_number = " + RandomGenerator.pick(weeks) + " "
                    + "AND t.calendar_year = " + RandomGenerator.pick(years) + " "
                    + "GROUP BY t.calendar_week_number, cu.cust_first_name, cu.cust_last_name, cu.cust_id "
                    + "ORDER BY sales DESC LIMIT 15";
            runAnalytics(p, sql);
        }
    }

    public static class SimpleLookUp extends SalesHistoryBase {
        @Override public void init(Map<String, Object> p) throws SwingBenchException { cacheData(p); }
        @Override public void execute(Map<String, Object> p) throws SwingBenchException {
            String b = session(p).connectionConfig().bucket;
            long custId = RandomGenerator.randomLong(1, 10_000);
            String sql = "SELECT COUNT(quantity_sold) AS cnt FROM " + q(b, ShSchema.SALES)
                    + " WHERE cust_id = " + custId;
            runAnalytics(p, sql);
        }
    }
}
