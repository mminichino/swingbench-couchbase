package com.codelry.util.database.swingbench.wizard;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import reactor.core.publisher.Flux;

/**
 * TPC-DS like generator focused on store_sales path used by common queries.
 * Scale 1 ≈ denser dims + ~1M store_sales; default 0.1 for local runs.
 */
public final class TpcdsDataGenerator {
    public static final String SCOPE = "tpcds";
    public static final Set<String> COLLECTIONS = Set.of(
            "date_dim", "time_dim", "item", "customer", "customer_address", "customer_demographics",
            "household_demographics", "store", "promotion", "store_sales", "store_returns",
            "warehouse", "ship_mode", "reason", "income_band", "call_center",
            "catalog_sales", "web_sales", "inventory"
    );

    private final CouchbaseSession session;
    private final double scale;
    private final KvBatchUpserter kv;

    public TpcdsDataGenerator(CouchbaseSession session, double scale, int threads) {
        this.session = session;
        this.scale = Math.max(0.01, scale);
        this.kv = new KvBatchUpserter(threads);
    }

    public void run() throws Exception {
        session.ensureScopeAndCollections(SCOPE, COLLECTIONS);
        Scope scope = session.scope(SCOPE);

        int items = Math.max(200, (int) (18_000 * scale));
        int customers = Math.max(1000, (int) (100_000 * scale));
        int stores = Math.max(5, (int) (12 * scale));
        int promotions = Math.max(50, (int) (300 * scale));
        int storeSales = Math.max(20_000, (int) (1_000_000 * scale));

        System.out.printf("TPC-DS generate scale=%.2f items=%d customers=%d stores=%d store_sales~=%d kvConcurrency=%d%n",
                scale, items, customers, stores, storeSales, kv.concurrency());

        List<Integer> dateSks = loadDateDim(scope);
        loadTimeDim(scope);
        loadItems(scope, items);
        loadCustomers(scope, customers);
        loadStores(scope, stores);
        loadPromotions(scope, promotions);
        loadIncomeBand(scope);
        loadShipModeReason(scope);
        loadStoreSales(scope, customers, items, stores, promotions, dateSks, storeSales);
        loadStoreReturns(scope, storeSales / 10, customers, items, stores, dateSks);

        new AnalyticsDatasetSetup(session).setup(SCOPE, COLLECTIONS);
        System.out.println("TPC-DS generation complete.");
    }

    private List<Integer> loadDateDim(Scope scope) {
        Collection c = scope.collection("date_dim");
        List<Integer> sks = new ArrayList<>();
        LocalDate start = LocalDate.of(1998, 1, 1);
        LocalDate end = LocalDate.of(2002, 12, 31);
        int sk = 1;
        List<KvBatchUpserter.Doc> docs = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1), sk++) {
            sks.add(sk);
            docs.add(KvBatchUpserter.doc(c, "date::" + sk, JsonObject.create()
                    .put("d_date_sk", sk)
                    .put("d_date_id", d.toString())
                    .put("d_date", d.toString())
                    .put("d_month_seq", d.getYear() * 12 + d.getMonthValue())
                    .put("d_week_seq", d.getDayOfYear() / 7)
                    .put("d_quarter_seq", d.getYear() * 4 + (d.getMonthValue() - 1) / 3)
                    .put("d_year", d.getYear())
                    .put("d_moy", d.getMonthValue())
                    .put("d_dom", d.getDayOfMonth())
                    .put("d_qoy", (d.getMonthValue() - 1) / 3 + 1)
                    .put("d_fy_year", d.getYear())
                    .put("d_day_name", d.getDayOfWeek().name())));
        }
        kv.upsertAll(docs);
        return sks;
    }

    private void loadTimeDim(Scope scope) {
        Collection c = scope.collection("time_dim");
        kv.upsertFlux(Flux.range(0, 24 * 60).map(i ->
                KvBatchUpserter.doc(c, "time::" + i, JsonObject.create()
                        .put("t_time_sk", i)
                        .put("t_time_id", String.format("%02d%02d", i / 60, i % 60))
                        .put("t_time", i)
                        .put("t_hour", i / 60)
                        .put("t_minute", i % 60)
                        .put("t_second", 0))));
    }

    private void loadItems(Scope scope, int items) {
        Collection c = scope.collection("item");
        kv.upsertFlux(Flux.range(1, items).map(i ->
                KvBatchUpserter.doc(c, "item::" + i, JsonObject.create()
                        .put("i_item_sk", i)
                        .put("i_item_id", "ITEM" + i)
                        .put("i_rec_start_date", "1998-01-01")
                        .put("i_item_desc", "Item desc " + i)
                        .put("i_current_price", RandomGenerator.randomDouble(0.5, 100))
                        .put("i_wholesale_cost", RandomGenerator.randomDouble(0.2, 80))
                        .put("i_brand_id", i % 100)
                        .put("i_brand", "Brand#" + (i % 100))
                        .put("i_class_id", i % 50)
                        .put("i_class", "Class#" + (i % 50))
                        .put("i_category_id", i % 10)
                        .put("i_category", "Category#" + (i % 10))
                        .put("i_manufact_id", i % 200)
                        .put("i_manufact", "Manufact#" + (i % 200))
                        .put("i_size", "M")
                        .put("i_formulation", "form")
                        .put("i_color", "color")
                        .put("i_units", "EACH")
                        .put("i_container", "BOX")
                        .put("i_manager_id", i % 20)
                        .put("i_product_name", "Product " + i))));
    }

    private void loadCustomers(Scope scope, int customers) {
        Collection cust = scope.collection("customer");
        Collection addr = scope.collection("customer_address");
        Collection cd = scope.collection("customer_demographics");
        Collection hd = scope.collection("household_demographics");
        kv.upsertFlux(Flux.range(1, customers).concatMap(i -> Flux.just(
                KvBatchUpserter.doc(addr, "caddr::" + i, JsonObject.create()
                        .put("ca_address_sk", i)
                        .put("ca_address_id", "ADDR" + i)
                        .put("ca_street_number", String.valueOf(i))
                        .put("ca_street_name", "Main")
                        .put("ca_city", "City" + (i % 100))
                        .put("ca_county", "County")
                        .put("ca_state", "TN")
                        .put("ca_zip", "37" + (100 + i % 100))
                        .put("ca_country", "United States")),
                KvBatchUpserter.doc(cd, "cdemo::" + i, JsonObject.create()
                        .put("cd_demo_sk", i)
                        .put("cd_gender", i % 2 == 0 ? "M" : "F")
                        .put("cd_marital_status", "M")
                        .put("cd_education_status", "College")
                        .put("cd_purchase_estimate", RandomGenerator.randomInteger(100, 10000))
                        .put("cd_credit_rating", "Good")
                        .put("cd_dep_count", RandomGenerator.randomInteger(0, 5))),
                KvBatchUpserter.doc(hd, "hdemo::" + i, JsonObject.create()
                        .put("hd_demo_sk", i)
                        .put("hd_income_band_sk", RandomGenerator.randomInteger(1, 20))
                        .put("hd_buy_potential", ">10000")
                        .put("hd_dep_count", RandomGenerator.randomInteger(0, 5))
                        .put("hd_vehicle_count", RandomGenerator.randomInteger(0, 3))),
                KvBatchUpserter.doc(cust, "customer::" + i, JsonObject.create()
                        .put("c_customer_sk", i)
                        .put("c_customer_id", "CUST" + i)
                        .put("c_current_cdemo_sk", i)
                        .put("c_current_hdemo_sk", i)
                        .put("c_current_addr_sk", i)
                        .put("c_first_name", "First" + i)
                        .put("c_last_name", "Last" + i)
                        .put("c_preferred_cust_flag", "Y")
                        .put("c_birth_year", RandomGenerator.randomInteger(1940, 2000))
                        .put("c_birth_country", "UNITED STATES")
                        .put("c_login", "user" + i)
                        .put("c_email_address", "user" + i + "@example.com")))));
    }

    private void loadStores(Scope scope, int stores) {
        Collection c = scope.collection("store");
        Collection wh = scope.collection("warehouse");
        Collection cc = scope.collection("call_center");
        kv.upsertFlux(Flux.range(1, stores).concatMap(i -> Flux.just(
                KvBatchUpserter.doc(c, "store::" + i, JsonObject.create()
                        .put("s_store_sk", i)
                        .put("s_store_id", "STORE" + i)
                        .put("s_store_name", "Store " + i)
                        .put("s_number_employees", RandomGenerator.randomInteger(10, 200))
                        .put("s_floor_space", RandomGenerator.randomInteger(1000, 20000))
                        .put("s_city", "City" + i)
                        .put("s_county", "County")
                        .put("s_state", "TN")
                        .put("s_zip", "3700" + i)
                        .put("s_country", "United States")
                        .put("s_gmt_offset", -5)
                        .put("s_tax_percentage", 0.08)),
                KvBatchUpserter.doc(wh, "warehouse::" + i, JsonObject.create()
                        .put("w_warehouse_sk", i)
                        .put("w_warehouse_id", "WH" + i)
                        .put("w_warehouse_name", "Warehouse " + i)
                        .put("w_city", "City" + i)
                        .put("w_state", "TN")
                        .put("w_country", "United States")),
                KvBatchUpserter.doc(cc, "call_center::" + i, JsonObject.create()
                        .put("cc_call_center_sk", i)
                        .put("cc_call_center_id", "CC" + i)
                        .put("cc_name", "Call Center " + i)
                        .put("cc_city", "City" + i)
                        .put("cc_state", "TN")
                        .put("cc_country", "United States")))));
    }

    private void loadPromotions(Scope scope, int promotions) {
        Collection c = scope.collection("promotion");
        kv.upsertFlux(Flux.range(1, promotions).map(i ->
                KvBatchUpserter.doc(c, "promo::" + i, JsonObject.create()
                        .put("p_promo_sk", i)
                        .put("p_promo_id", "PROMO" + i)
                        .put("p_start_date_sk", 1)
                        .put("p_end_date_sk", 1000)
                        .put("p_item_sk", RandomGenerator.randomInteger(1, 100))
                        .put("p_cost", RandomGenerator.randomDouble(100, 5000))
                        .put("p_response_target", 1)
                        .put("p_promo_name", "Promo " + i)
                        .put("p_channel_dmail", "Y")
                        .put("p_channel_email", "N")
                        .put("p_channel_tv", "N")
                        .put("p_purpose", "Unknown"))));
    }

    private void loadIncomeBand(Scope scope) {
        Collection c = scope.collection("income_band");
        kv.upsertFlux(Flux.range(1, 20).map(i ->
                KvBatchUpserter.doc(c, "ib::" + i, JsonObject.create()
                        .put("ib_income_band_sk", i)
                        .put("ib_lower_bound", i * 10000)
                        .put("ib_upper_bound", (i + 1) * 10000))));
    }

    private void loadShipModeReason(Scope scope) {
        Collection sm = scope.collection("ship_mode");
        Collection reason = scope.collection("reason");
        String[] modes = {"AIR", "TRUCK", "MAIL", "SHIP", "RAIL"};
        List<KvBatchUpserter.Doc> docs = new ArrayList<>();
        for (int i = 1; i <= modes.length; i++) {
            docs.add(KvBatchUpserter.doc(sm, "sm::" + i, JsonObject.create()
                    .put("sm_ship_mode_sk", i)
                    .put("sm_ship_mode_id", "SM" + i)
                    .put("sm_type", modes[i - 1])
                    .put("sm_code", modes[i - 1])
                    .put("sm_carrier", "Carrier" + i)
                    .put("sm_contract", "Contract")));
        }
        for (int i = 1; i <= 10; i++) {
            docs.add(KvBatchUpserter.doc(reason, "reason::" + i, JsonObject.create()
                    .put("r_reason_sk", i)
                    .put("r_reason_id", "R" + i)
                    .put("r_reason_desc", "Reason " + i)));
        }
        kv.upsertAll(docs);
    }

    private void loadStoreSales(Scope scope, int customers, int items, int stores, int promotions,
                                List<Integer> dateSks, int storeSales) {
        Collection ss = scope.collection("store_sales");
        Collection inv = scope.collection("inventory");
        Collection cs = scope.collection("catalog_sales");
        Collection ws = scope.collection("web_sales");
        kv.upsertFlux(Flux.range(1, storeSales).concatMap(id -> {
            int item = RandomGenerator.randomInteger(1, items);
            int cust = RandomGenerator.randomInteger(1, customers);
            int store = RandomGenerator.randomInteger(1, stores);
            int dateSk = RandomGenerator.pick(dateSks);
            int promo = RandomGenerator.randomInteger(1, promotions);
            double price = RandomGenerator.randomDouble(1, 200);
            int qty = RandomGenerator.randomInteger(1, 10);
            List<KvBatchUpserter.Doc> docs = new ArrayList<>(4);
            docs.add(KvBatchUpserter.doc(ss, "ss::" + id, JsonObject.create()
                    .put("ss_sold_date_sk", dateSk)
                    .put("ss_sold_time_sk", RandomGenerator.randomInteger(0, 1439))
                    .put("ss_item_sk", item)
                    .put("ss_customer_sk", cust)
                    .put("ss_cdemo_sk", cust)
                    .put("ss_hdemo_sk", cust)
                    .put("ss_addr_sk", cust)
                    .put("ss_store_sk", store)
                    .put("ss_promo_sk", promo)
                    .put("ss_ticket_number", id)
                    .put("ss_quantity", qty)
                    .put("ss_wholesale_cost", price * 0.6)
                    .put("ss_list_price", price)
                    .put("ss_sales_price", price * 0.9)
                    .put("ss_ext_sales_price", price * 0.9 * qty)
                    .put("ss_ext_wholesale_cost", price * 0.6 * qty)
                    .put("ss_ext_list_price", price * qty)
                    .put("ss_ext_tax", price * qty * 0.08)
                    .put("ss_coupon_amt", 0)
                    .put("ss_net_paid", price * 0.9 * qty)
                    .put("ss_net_paid_inc_tax", price * 0.9 * qty * 1.08)
                    .put("ss_net_profit", price * 0.3 * qty)));
            if (id <= storeSales / 5) {
                docs.add(KvBatchUpserter.doc(cs, "cs::" + id, JsonObject.create()
                        .put("cs_sold_date_sk", dateSk)
                        .put("cs_item_sk", item)
                        .put("cs_bill_customer_sk", cust)
                        .put("cs_quantity", qty)
                        .put("cs_ext_sales_price", price * qty)
                        .put("cs_net_profit", price * 0.25 * qty)));
                docs.add(KvBatchUpserter.doc(ws, "ws::" + id, JsonObject.create()
                        .put("ws_sold_date_sk", dateSk)
                        .put("ws_item_sk", item)
                        .put("ws_bill_customer_sk", cust)
                        .put("ws_quantity", qty)
                        .put("ws_ext_sales_price", price * qty)
                        .put("ws_net_profit", price * 0.2 * qty)));
            }
            if (id <= items) {
                docs.add(KvBatchUpserter.doc(inv, "inv::" + store + "::" + item + "::" + dateSk, JsonObject.create()
                        .put("inv_date_sk", dateSk)
                        .put("inv_item_sk", item)
                        .put("inv_warehouse_sk", store)
                        .put("inv_quantity_on_hand", RandomGenerator.randomInteger(0, 1000))));
            }
            return Flux.fromIterable(docs);
        }));
    }

    private void loadStoreReturns(Scope scope, int returns, int customers, int items, int stores,
                                  List<Integer> dateSks) {
        Collection sr = scope.collection("store_returns");
        kv.upsertFlux(Flux.range(1, returns).map(i -> {
            double amt = RandomGenerator.randomDouble(1, 200);
            return KvBatchUpserter.doc(sr, "sr::" + i, JsonObject.create()
                    .put("sr_returned_date_sk", RandomGenerator.pick(dateSks))
                    .put("sr_item_sk", RandomGenerator.randomInteger(1, items))
                    .put("sr_customer_sk", RandomGenerator.randomInteger(1, customers))
                    .put("sr_store_sk", RandomGenerator.randomInteger(1, stores))
                    .put("sr_reason_sk", RandomGenerator.randomInteger(1, 10))
                    .put("sr_ticket_number", i)
                    .put("sr_return_quantity", RandomGenerator.randomInteger(1, 5))
                    .put("sr_return_amt", amt)
                    .put("sr_return_tax", amt * 0.08)
                    .put("sr_return_amt_inc_tax", amt * 1.08)
                    .put("sr_fee", RandomGenerator.randomDouble(0, 5))
                    .put("sr_return_ship_cost", RandomGenerator.randomDouble(0, 10))
                    .put("sr_refunded_cash", amt)
                    .put("sr_reversed_charge", 0)
                    .put("sr_store_credit", 0)
                    .put("sr_net_loss", amt * 0.1));
        }));
    }
}
