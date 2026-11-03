package com.codelry.util.database.swingbench.wizard;

import com.codelry.util.database.swingbench.benchmarks.sh.ShSchema;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;

import java.time.LocalDate;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import reactor.core.publisher.Flux;

/**
 * Sales History scale generator. Scale 1 ≈ 10k customers, 200 products, ~500k sales.
 * Swingbench default scale 0.1 is supported.
 */
public final class ShDataGenerator {
    private final CouchbaseSession session;
    private final double scale;
    private final KvBatchUpserter kv;

    private static final String[] CHANNEL_DESCS = {"Internet", "Partners", "Direct Sales", "Tele Sales", "Catalog"};
    private static final String[] ISO = {"US", "UK", "DE", "FR", "JP", "AU", "CA", "BR", "IN", "CN",
            "MX", "IT", "ES", "NL", "SE", "NO", "DK", "FI", "IE", "NZ"};

    public ShDataGenerator(CouchbaseSession session, double scale, int threads) {
        this.session = session;
        this.scale = Math.max(0.01, scale);
        this.kv = new KvBatchUpserter(threads);
    }

    public void run() throws Exception {
        session.ensureScopeAndCollections(ShSchema.SCOPE, ShSchema.COLLECTIONS);
        Scope scope = session.scope(ShSchema.SCOPE);

        int products = Math.max(50, (int) (200 * scale));
        int customers = Math.max(1000, (int) (10_000 * scale));
        int promotions = Math.max(20, (int) (50 * scale));
        int salesTarget = Math.max(10_000, (int) (500_000 * scale));

        System.out.printf("SH generate scale=%.2f products=%d customers=%d promotions=%d sales~=%d kvConcurrency=%d%n",
                scale, products, customers, promotions, salesTarget, kv.concurrency());

        loadChannels(scope);
        loadCountries(scope);
        List<String> timeIds = loadTimes(scope);
        loadProducts(scope, products);
        loadPromotions(scope, promotions);
        loadCustomers(scope, customers);
        loadSales(scope, customers, products, promotions, timeIds, salesTarget);

        new AnalyticsDatasetSetup(session).setup(ShSchema.SCOPE, ShSchema.COLLECTIONS);
        System.out.println("SH generation complete.");
    }

    private void loadChannels(Scope scope) {
        Collection c = scope.collection(ShSchema.CHANNELS);
        kv.upsertFlux(Flux.range(0, CHANNEL_DESCS.length).map(i ->
                KvBatchUpserter.doc(c, "channel::" + (i + 1), JsonObject.create()
                        .put("channel_id", i + 1)
                        .put("channel_desc", CHANNEL_DESCS[i])
                        .put("channel_class", i < 2 ? "Indirect" : "Direct")
                        .put("channel_class_id", i < 2 ? 1 : 2)
                        .put("channel_total", "Channel total")
                        .put("channel_total_id", 1))));
    }

    private void loadCountries(Scope scope) {
        Collection c = scope.collection(ShSchema.COUNTRIES);
        kv.upsertFlux(Flux.range(0, ISO.length).map(i ->
                KvBatchUpserter.doc(c, "country::" + (i + 1), JsonObject.create()
                        .put("country_id", i + 1)
                        .put("country_iso_code", ISO[i])
                        .put("country_name", ISO[i] + " Country")
                        .put("country_subregion", "Subregion")
                        .put("country_subregion_id", 1)
                        .put("country_region", "Region")
                        .put("country_region_id", 1)
                        .put("country_total", "World")
                        .put("country_total_id", 1))));
    }

    private List<String> loadTimes(Scope scope) {
        Collection c = scope.collection(ShSchema.TIMES);
        List<String> ids = new ArrayList<>();
        LocalDate start = LocalDate.of(2020, 1, 1);
        LocalDate end = LocalDate.of(2023, 12, 31);
        WeekFields wf = WeekFields.of(Locale.US);
        List<KvBatchUpserter.Doc> docs = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            String id = d.toString();
            ids.add(id);
            int week = d.get(wf.weekOfWeekBasedYear());
            int q = (d.getMonthValue() - 1) / 3 + 1;
            docs.add(KvBatchUpserter.doc(c, "time::" + id, JsonObject.create()
                    .put("time_id", id)
                    .put("day_name", d.getDayOfWeek().name())
                    .put("day_number_in_month", d.getDayOfMonth())
                    .put("day_number_in_year", d.getDayOfYear())
                    .put("calendar_year", d.getYear())
                    .put("calendar_month_number", d.getMonthValue())
                    .put("calendar_month_desc", String.format("%d-%02d", d.getYear(), d.getMonthValue()))
                    .put("calendar_quarter_number", q)
                    .put("calendar_quarter_desc", d.getYear() + "-" + q)
                    .put("calendar_week_number", week)));
        }
        kv.upsertAll(docs);
        return ids;
    }

    private void loadProducts(Scope scope, int products) {
        Collection c = scope.collection(ShSchema.PRODUCTS);
        kv.upsertFlux(Flux.range(1, products).map(i -> {
            double price = RandomGenerator.randomDouble(5, 500);
            return KvBatchUpserter.doc(c, "product::" + i, JsonObject.create()
                    .put("prod_id", i)
                    .put("prod_name", "Product " + i)
                    .put("prod_desc", "Desc " + i)
                    .put("prod_subcategory", "Subcat " + (i % 20))
                    .put("prod_category", "Cat " + (i % 10))
                    .put("prod_list_price", Math.round(price * 100.0) / 100.0)
                    .put("prod_min_price", Math.round(price * 80.0) / 100.0)
                    .put("prod_status", "active"));
        }));
    }

    private void loadPromotions(Scope scope, int promotions) {
        Collection c = scope.collection(ShSchema.PROMOTIONS);
        kv.upsertFlux(Flux.range(0, promotions + 1).map(i ->
                KvBatchUpserter.doc(c, "promo::" + i, JsonObject.create()
                        .put("promo_id", i)
                        .put("promo_name", i == 0 ? "NO PROMOTION" : "Promo " + i)
                        .put("promo_cost", i * 10.0)
                        .put("promo_begin_date", "2020-01-01")
                        .put("promo_end_date", "2023-12-31"))));
    }

    private void loadCustomers(Scope scope, int customers) {
        Collection c = scope.collection(ShSchema.CUSTOMERS);
        Collection demo = scope.collection(ShSchema.SUPPLEMENTARY_DEMOGRAPHICS);
        kv.upsertFlux(Flux.range(1, customers).concatMap(id -> Flux.just(
                KvBatchUpserter.doc(c, "customer::" + id, JsonObject.create()
                        .put("cust_id", id)
                        .put("cust_first_name", "First" + id)
                        .put("cust_last_name", "Last" + id)
                        .put("cust_gender", id % 2 == 0 ? "M" : "F")
                        .put("cust_year_of_birth", RandomGenerator.randomInteger(1950, 2005))
                        .put("cust_marital_status", "married")
                        .put("cust_street_address", id + " Main St")
                        .put("cust_postal_code", "1000" + (id % 100))
                        .put("cust_city", "City" + (id % 50))
                        .put("cust_city_id", (id % 50) + 1)
                        .put("cust_state_province", "State")
                        .put("cust_state_province_id", 1)
                        .put("country_id", RandomGenerator.randomInteger(1, ISO.length))
                        .put("cust_main_phone_number", "555-" + id)
                        .put("cust_income_level", "medium")
                        .put("cust_credit_limit", RandomGenerator.randomInteger(1000, 20000))),
                KvBatchUpserter.doc(demo, "demo::" + id, JsonObject.create()
                        .put("cust_id", id)
                        .put("education", "College")
                        .put("occupation", "Professional")))));
    }

    private void loadSales(Scope scope, int customers, int products, int promotions,
                           List<String> timeIds, int salesTarget) {
        Collection sales = scope.collection(ShSchema.SALES);
        kv.upsertFlux(Flux.range(1, salesTarget).map(id -> {
            int prod = RandomGenerator.randomInteger(1, products);
            long cust = RandomGenerator.randomLong(1, customers);
            String timeId = RandomGenerator.pick(timeIds);
            int channel = RandomGenerator.randomInteger(1, CHANNEL_DESCS.length);
            int promo = RandomGenerator.randomInteger(0, promotions);
            double amount = RandomGenerator.randomDouble(5, 500);
            int qty = RandomGenerator.randomInteger(1, 5);
            return KvBatchUpserter.doc(sales, "sale::" + id, JsonObject.create()
                    .put("sale_id", id)
                    .put("prod_id", prod)
                    .put("cust_id", cust)
                    .put("time_id", timeId)
                    .put("channel_id", channel)
                    .put("promo_id", promo)
                    .put("quantity_sold", qty)
                    .put("amount_sold", Math.round(amount * qty * 100.0) / 100.0));
        }));
    }
}
