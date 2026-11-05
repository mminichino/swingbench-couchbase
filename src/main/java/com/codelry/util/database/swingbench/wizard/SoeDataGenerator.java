package com.codelry.util.database.swingbench.wizard;

import com.codelry.util.database.swingbench.benchmarks.soe.SoeIndexes;
import com.codelry.util.database.swingbench.benchmarks.soe.SoeSchema;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.keys.Counters;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.codelry.util.database.swingbench.util.SeedData;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import reactor.core.publisher.Flux;

/**
 * SOE 2.0 loader. Scale 1 uses the Swingbench {@code soe2.xml} cardinalities
 * (about 16 million documents). Scaleable tables grow linearly with {@code -scale}.
 */
public final class SoeDataGenerator {
    private final CouchbaseSession session;
    private final String scopeName;
    private final int scale;
    private final KvBatchUpserter kv;

    public SoeDataGenerator(CouchbaseSession session, String scopeName, int scale, int threads) {
        this.session = session;
        this.scopeName = scopeName;
        this.scale = Math.max(1, scale);
        this.kv = new KvBatchUpserter(threads);
    }

    public void run(long connectionNanos) throws Exception {
        long ddlStart = System.nanoTime();
        session.ensureScopeAndCollections(scopeName, SoeSchema.COLLECTIONS);
        long collectionNanos = System.nanoTime() - ddlStart;
        Scope scope = session.scope(scopeName);
        Counters counters = new Counters(scope.collection(SoeSchema.COUNTERS));

        // soe2.xml: dimensions are fixed; customers, addresses, cards, orders, and logons scale.
        int products = 1_000;
        int warehouses = 1_000;
        int customers = 1_000_000 * scale;
        int addresses = 1_500_000 * scale;
        int cards = 1_500_000 * scale;
        int orders = 1_429_790 * scale;
        int logons = 2_382_984 * scale;

        System.out.printf("Generating SOE scale=%d products=%d warehouses=%d customers=%d addresses=%d cards=%d orders=%d logons=%d kvConcurrency=%d%n",
                scale, products, warehouses, customers, addresses, cards, orders, logons, kv.concurrency());

        long dataStart = System.nanoTime();
        loadProducts(scope, products);
        loadWarehouses(scope, warehouses);
        loadInventories(scope, products, warehouses);
        loadCustomers(scope, customers);
        loadAddresses(scope, addresses, customers);
        loadCards(scope, cards, customers);
        loadOrders(scope, customers, warehouses, products, orders);
        loadLogons(scope, logons, customers);
        counters.ensure(Counters.CUSTOMER_SEQ, customers + 1);
        counters.ensure(Counters.ADDRESS_SEQ, addresses + 1L);
        counters.ensure(Counters.CARD_SEQ, cards + 1L);
        counters.ensure(Counters.ORDERS_SEQ, orders + 1L);
        counters.ensure(Counters.LOGON_SEQ, logons + 1L);
        writeMetadata(scope, 1, customers, 1, orders);
        long dataNanos = System.nanoTime() - dataStart;

        long indexStart = System.nanoTime();
        SoeIndexes.createAll(session, session.connectionConfig().bucket, scopeName);
        long indexNanos = collectionNanos + (System.nanoTime() - indexStart);

        SoeLoadReport.print(session, scopeName, connectionNanos, dataNanos, indexNanos,
                kv.documentsUpserted(), kv.batchesCompleted());
    }

    private void loadProducts(Scope scope, int products) {
        Collection coll = scope.collection(SoeSchema.PRODUCT_INFORMATION);
        Collection desc = scope.collection(SoeSchema.PRODUCT_DESCRIPTIONS);
        kv.upsertFlux(Flux.range(1, products).concatMap(i -> {
            double price = RandomGenerator.randomDouble(5, 500);
            JsonObject p = JsonObject.create()
                    .put("product_id", i)
                    .put("product_name", "Product " + i)
                    .put("product_description", "Description for product " + i)
                    .put("category_id", RandomGenerator.randomInteger(1, 199))
                    .put("weight_class", RandomGenerator.randomInteger(1, 5))
                    .put("supplier_id", RandomGenerator.randomInteger(1, 100))
                    .put("product_status", "orderable")
                    .put("list_price", Math.round(price * 100.0) / 100.0)
                    .put("min_price", Math.round(price * 80.0) / 100.0)
                    .put("catalog_url", "http://example.com/p/" + i);
            JsonObject d = JsonObject.create()
                    .put("product_id", i)
                    .put("language_id", "US")
                    .put("translated_name", "Product " + i)
                    .put("translated_description", "Description for product " + i);
            return Flux.just(
                    KvBatchUpserter.doc(coll, DocumentKeys.product(i), p),
                    KvBatchUpserter.doc(desc, DocumentKeys.productDescription(i, "US"), d));
        }));
    }

    private void loadWarehouses(Scope scope, int warehouses) {
        Collection coll = scope.collection(SoeSchema.WAREHOUSES);
        kv.upsertFlux(Flux.range(1, warehouses).map(i -> {
            JsonObject w = JsonObject.create()
                    .put("warehouse_id", i)
                    .put("warehouse_name", "Warehouse Number " + i)
                    .put("location_id", RandomGenerator.randomInteger(1, 9999));
            return KvBatchUpserter.doc(coll, DocumentKeys.warehouse(i), w);
        }));
    }

    private void loadInventories(Scope scope, int products, int warehouses) {
        // soe2.xml: 800–1000 inventory rows per warehouse (not a full product×warehouse cross product).
        Collection coll = scope.collection(SoeSchema.INVENTORIES);
        kv.upsertFlux(Flux.range(1, warehouses).concatMap(w -> {
            int rows = RandomGenerator.randomInteger(800, Math.min(1000, products));
            return Flux.range(1, rows).map(productId -> {
                JsonObject inv = JsonObject.create()
                        .put("product_id", productId)
                        .put("warehouse_id", w)
                        .put("quantity_on_hand", RandomGenerator.randomInteger(10, 1000));
                return KvBatchUpserter.doc(coll, DocumentKeys.inventory(productId, w), inv);
            });
        }));
    }

    private void loadCustomers(Scope scope, int customers) {
        List<String> firstNames = SeedData.loadLines("data/lowerfirstnames.txt");
        List<String> lastNames = SeedData.loadLines("data/lowerlastnames.txt");

        Collection custColl = scope.collection(SoeSchema.CUSTOMERS);

        kv.upsertFlux(Flux.range(1, customers).map(id -> {
            String first = RandomGenerator.pick(firstNames);
            String last = RandomGenerator.pick(lastNames);
            Instant now = Instant.now();
            JsonObject c = JsonObject.create()
                    .put("customer_id", id)
                    .put("cust_first_name", first)
                    .put("cust_last_name", last)
                    .put("nls_language", "US")
                    .put("nls_territory", "AMERICA")
                    .put("credit_limit", RandomGenerator.randomInteger(100, 5000))
                    .put("cust_email", first + "." + last + id + "@example.com")
                    .put("account_mgr_id", RandomGenerator.randomInteger(145, 171))
                    .put("customer_since", now.minus(365, ChronoUnit.DAYS).toString())
                    .put("customer_class", "Ocasional")
                    .put("suggestions", "Music")
                    .put("dob", now.minus(30L * 365, ChronoUnit.DAYS).toString())
                    .put("mailshot", "Y")
                    .put("partner_mailshot", "N")
                    .put("preferred_address", id)
                    .put("preferred_card", id);
            return KvBatchUpserter.doc(custColl, DocumentKeys.customer(id), c);
        }));
    }

    private void loadAddresses(Scope scope, int addresses, int customers) {
        List<String> towns = SeedData.loadLines("data/towns.txt");
        List<String> counties = SeedData.loadLines("data/counties.txt");
        List<String> countries = SeedData.loadLines("data/countries.txt");
        Collection addrColl = scope.collection(SoeSchema.ADDRESSES);
        kv.upsertFlux(Flux.range(1, addresses).map(id -> {
            long customerId = ((id - 1L) % customers) + 1;
            JsonObject a = JsonObject.create()
                    .put("address_id", id)
                    .put("customer_id", customerId)
                    .put("date_created", Instant.now().toString())
                    .put("house_no_or_name", String.valueOf(RandomGenerator.randomInteger(1, 200)))
                    .put("street_name", "Street Name")
                    .put("town", RandomGenerator.pick(towns))
                    .put("county", RandomGenerator.pick(counties))
                    .put("country", RandomGenerator.pick(countries))
                    .put("post_code", "Postcode");
            return KvBatchUpserter.doc(addrColl, DocumentKeys.address(id), a);
        }));
    }

    private void loadCards(Scope scope, int cards, int customers) {
        Collection cardColl = scope.collection(SoeSchema.CARD_DETAILS);
        kv.upsertFlux(Flux.range(1, cards).map(id -> {
            long customerId = ((id - 1L) % customers) + 1;
            Instant now = Instant.now();
            JsonObject card = JsonObject.create()
                    .put("card_id", id)
                    .put("customer_id", customerId)
                    .put("card_type", "Visa (Debit)")
                    .put("card_number", RandomGenerator.randomLong(1_111_111_111L, 9_999_999_999L))
                    .put("expiry_date", now.plus(400, ChronoUnit.DAYS).toString())
                    .put("is_valid", "Y")
                    .put("security_code", RandomGenerator.randomInteger(1111, 9999));
            return KvBatchUpserter.doc(cardColl, DocumentKeys.card(id), card);
        }));
    }

    private void loadLogons(Scope scope, int logons, int customers) {
        Collection logon = scope.collection(SoeSchema.LOGON);
        kv.upsertFlux(Flux.range(1, logons).map(id -> {
            long customerId = RandomGenerator.randomLong(1, customers);
            JsonObject row = JsonObject.create()
                    .put("logon_id", id)
                    .put("customer_id", customerId)
                    .put("logon_date", Instant.now().minus(RandomGenerator.randomInteger(0, 3650), ChronoUnit.DAYS).toString());
            return KvBatchUpserter.doc(logon, DocumentKeys.logon(id), row);
        }));
    }

    private void loadOrders(Scope scope, int customers, int warehouses, int products, int orders) {
        Collection orderColl = scope.collection(SoeSchema.ORDERS);
        Collection itemColl = scope.collection(SoeSchema.ORDER_ITEMS);

        kv.upsertFlux(Flux.range(1, orders).concatMap(orderId -> {
            long custId = RandomGenerator.randomLong(1, customers);
            int wh = RandomGenerator.randomInteger(1, warehouses);
            Instant now = Instant.now().minus(RandomGenerator.randomInteger(0, 30), ChronoUnit.DAYS);
            int lines = RandomGenerator.randomInteger(1, 10);
            double total = 0;
            KvBatchUpserter.Doc[] docs = new KvBatchUpserter.Doc[lines + 1];
            for (int line = 0; line < lines; line++) {
                int prod = RandomGenerator.randomInteger(1, products);
                double price = RandomGenerator.randomDouble(5, 200);
                total += price;
                JsonObject item = JsonObject.create()
                        .put("order_id", orderId)
                        .put("line_item_id", line)
                        .put("product_id", prod)
                        .put("unit_price", Math.round(price * 100.0) / 100.0)
                        .put("quantity", 1)
                        .put("gift_wrap", "None")
                        .put("condition", "New")
                        .put("estimated_delivery", now.plus(3, ChronoUnit.DAYS).toString());
                docs[line] = KvBatchUpserter.doc(itemColl, DocumentKeys.orderItem(orderId, line), item);
            }
            JsonObject order = JsonObject.create()
                    .put("order_id", orderId)
                    .put("order_date", now.toString())
                    .put("order_mode", "online")
                    .put("customer_id", custId)
                    .put("order_status", RandomGenerator.randomInteger(0, 10))
                    .put("order_total", Math.round(total * 100.0) / 100.0)
                    .put("sales_rep_id", RandomGenerator.randomInteger(145, 171))
                    .put("warehouse_id", wh)
                    .put("delivery_type", "Standard")
                    .put("cost_of_delivery", RandomGenerator.randomInteger(1, 5))
                    .put("wait_till_all_available", "ship_asap");
            docs[lines] = KvBatchUpserter.doc(orderColl, DocumentKeys.order(orderId), order);
            return Flux.fromArray(docs);
        }));
    }

    private void writeMetadata(Scope scope, long minCust, long maxCust, long minOrder, long maxOrder) {
        Collection meta = scope.collection(SoeSchema.ORDERENTRY_METADATA);
        kv.upsertAll(List.of(
                metaDoc(meta, "SOE_MIN_CUSTOMER_ID", minCust),
                metaDoc(meta, "SOE_MAX_CUSTOMER_ID", maxCust),
                metaDoc(meta, "SOE_MIN_ORDER_ID", minOrder),
                metaDoc(meta, "SOE_MAX_ORDER_ID", maxOrder)));
    }

    private static KvBatchUpserter.Doc metaDoc(Collection meta, String key, long value) {
        return KvBatchUpserter.doc(meta, DocumentKeys.metadata(key), JsonObject.create()
                .put("metadata_key", key)
                .put("metadata_value", Long.toString(value)));
    }
}
