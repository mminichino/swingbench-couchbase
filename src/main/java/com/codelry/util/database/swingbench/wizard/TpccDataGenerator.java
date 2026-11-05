package com.codelry.util.database.swingbench.wizard;

import com.codelry.util.database.swingbench.benchmarks.tpcc.TpccSchema;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonArray;
import com.couchbase.client.java.json.JsonObject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import reactor.core.publisher.Flux;

/**
 * TPC-C loader. {@code warehouses} is the scale parameter (Swingbench warehouse count).
 * Items are capped for practical demo sizes unless {@code fullCatalog} is true.
 */
public final class TpccDataGenerator {
    private final CouchbaseSession session;
    private final String scopeName;
    private final int warehouses;
    private final KvBatchUpserter kv;
    private final int itemCount;
    private final int customersPerDistrict;

    public TpccDataGenerator(CouchbaseSession session, String scopeName, int warehouses, int threads,
                             boolean fullCatalog) {
        this(session, scopeName, warehouses, threads, fullCatalog,
                fullCatalog ? TpccSchema.CUSTOMERS_PER_DISTRICT : 100);
    }

    public TpccDataGenerator(CouchbaseSession session, String scopeName, int warehouses, int threads,
                             boolean fullCatalog, int customersPerDistrict) {
        this.session = session;
        this.scopeName = scopeName;
        this.warehouses = Math.max(1, warehouses);
        this.kv = new KvBatchUpserter(threads);
        this.itemCount = fullCatalog ? TpccSchema.MAX_ITEMS : Math.min(1000, TpccSchema.MAX_ITEMS);
        this.customersPerDistrict = Math.max(1, customersPerDistrict);
    }

    public void run() throws Exception {
        session.ensureScopeAndCollections(scopeName, TpccSchema.COLLECTIONS);
        Scope scope = session.scope(scopeName);
        System.out.println("Transactions use key-value access; no secondary indexes.");
        System.out.printf("Generating TPC-C warehouses=%d items=%d customers/district=%d kvConcurrency=%d%n",
                warehouses, itemCount, customersPerDistrict, kv.concurrency());

        loadItems(scope);
        loadWarehousesAndStock(scope);
        writeMetadata(scope);
        System.out.println("TPC-C generation complete.");
    }

    private void loadItems(Scope scope) {
        Collection items = scope.collection(TpccSchema.ITEM);
        kv.upsertFlux(Flux.range(1, itemCount).map(i -> {
            JsonObject item = JsonObject.create()
                    .put("i_id", i)
                    .put("i_im_id", RandomGenerator.randomInteger(1, 10000))
                    .put("i_name", "Item-" + i)
                    .put("i_price", Math.round(RandomGenerator.randomDouble(1, 100) * 100.0) / 100.0)
                    .put("i_data", "data-" + i);
            return KvBatchUpserter.doc(items, DocumentKeys.tpccItem(i), item);
        }));
    }

    private void loadWarehousesAndStock(Scope scope) {
        Collection wh = scope.collection(TpccSchema.WAREHOUSE);
        Collection dist = scope.collection(TpccSchema.DISTRICT);
        Collection cust = scope.collection(TpccSchema.CUSTOMER);
        Collection stock = scope.collection(TpccSchema.STOCK);
        Collection orders = scope.collection(TpccSchema.ORDERS);
        Collection newOrder = scope.collection(TpccSchema.NEW_ORDER);
        Collection names = scope.collection(TpccSchema.CUSTOMER_BY_NAME);

        kv.upsertFlux(Flux.range(1, warehouses).concatMap(wId -> {
            List<KvBatchUpserter.Doc> docs = new ArrayList<>();
            docs.add(KvBatchUpserter.doc(wh, DocumentKeys.tpccWarehouse(wId), JsonObject.create()
                    .put("w_id", wId)
                    .put("w_name", "W" + wId)
                    .put("w_street_1", "Street1")
                    .put("w_street_2", "Street2")
                    .put("w_city", "City")
                    .put("w_state", "CA")
                    .put("w_zip", "123456789")
                    .put("w_tax", 0.1)
                    .put("w_ytd", 0.0)));

            for (int d = 1; d <= TpccSchema.DISTRICTS_PER_WAREHOUSE; d++) {
                int seededOrders = 10;
                docs.add(KvBatchUpserter.doc(dist, DocumentKeys.tpccDistrict(wId, d), JsonObject.create()
                        .put("d_id", d)
                        .put("d_w_id", wId)
                        .put("d_name", "D" + d)
                        .put("d_street_1", "Street1")
                        .put("d_street_2", "Street2")
                        .put("d_city", "City")
                        .put("d_state", "CA")
                        .put("d_zip", "123456789")
                        .put("d_tax", 0.05)
                        .put("d_ytd", 0.0)
                        .put("d_next_o_id", seededOrders + 1)));

                Map<String, List<JsonObject>> byLast = new HashMap<>();
                for (int c = 1; c <= customersPerDistrict; c++) {
                    String last = randomLast(c);
                    String first = "First" + c;
                    int lastOrder = 0;
                    for (int o = c; o <= seededOrders; o += customersPerDistrict) {
                        lastOrder = o;
                    }
                    JsonObject customer = JsonObject.create()
                            .put("c_id", c)
                            .put("c_d_id", d)
                            .put("c_w_id", wId)
                            .put("c_first", first)
                            .put("c_middle", "OE")
                            .put("c_last", last)
                            .put("c_street_1", "Street1")
                            .put("c_street_2", "Street2")
                            .put("c_city", "City")
                            .put("c_state", "CA")
                            .put("c_zip", "123456789")
                            .put("c_phone", "555-0100")
                            .put("c_since", Instant.now().toString())
                            .put("c_credit", c % 10 == 0 ? "BC" : "GC")
                            .put("c_credit_lim", 50000)
                            .put("c_discount", 0.1)
                            .put("c_balance", -10.0)
                            .put("c_ytd_payment", 10.0)
                            .put("c_payment_cnt", 1)
                            .put("c_delivery_cnt", 0)
                            .put("c_data", "customer-data-" + c);
                    if (lastOrder > 0) {
                        customer.put("c_last_o_id", lastOrder);
                    }
                    docs.add(KvBatchUpserter.doc(cust, DocumentKeys.tpccCustomer(wId, d, c), customer));
                    byLast.computeIfAbsent(last, key -> new ArrayList<>()).add(JsonObject.create()
                            .put("c_id", c)
                            .put("c_first", first));
                }
                for (Map.Entry<String, List<JsonObject>> entry : byLast.entrySet()) {
                    entry.getValue().sort(Comparator.comparing(row -> row.getString("c_first")));
                    JsonArray matches = JsonArray.create();
                    for (JsonObject row : entry.getValue()) {
                        matches.add(row);
                    }
                    docs.add(KvBatchUpserter.doc(names, DocumentKeys.tpccCustomerName(wId, d, entry.getKey()),
                            JsonObject.create().put("customers", matches)));
                }

                int oldestNew = Math.max(1, seededOrders - 4);
                docs.add(KvBatchUpserter.doc(newOrder, DocumentKeys.tpccNewOrderHead(wId, d), JsonObject.create()
                        .put("oldest", oldestNew)
                        .put("next", seededOrders + 1)));

                for (int o = 1; o <= seededOrders; o++) {
                    int cId = ((o - 1) % customersPerDistrict) + 1;
                    int olCnt = 5;
                    JsonArray lines = JsonArray.create();
                    for (int ol = 1; ol <= olCnt; ol++) {
                        int iId = RandomGenerator.randomInteger(1, itemCount);
                        lines.add(JsonObject.create()
                                .put("ol_o_id", o)
                                .put("ol_d_id", d)
                                .put("ol_w_id", wId)
                                .put("ol_number", ol)
                                .put("ol_i_id", iId)
                                .put("ol_supply_w_id", wId)
                                .putNull("ol_delivery_d")
                                .put("ol_quantity", 1)
                                .put("ol_amount", 10.0)
                                .put("ol_dist_info", "dist"));
                    }
                    docs.add(KvBatchUpserter.doc(orders, DocumentKeys.tpccOrder(wId, d, o), JsonObject.create()
                            .put("o_id", o)
                            .put("o_d_id", d)
                            .put("o_w_id", wId)
                            .put("o_c_id", cId)
                            .put("o_entry_d", Instant.now().toString())
                            .putNull("o_carrier_id")
                            .put("o_ol_cnt", olCnt)
                            .put("o_all_local", 1)
                            .put("o_lines", lines)));
                }
            }

            for (int i = 1; i <= itemCount; i++) {
                JsonObject s = JsonObject.create()
                        .put("s_i_id", i)
                        .put("s_w_id", wId)
                        .put("s_quantity", RandomGenerator.randomInteger(10, 100))
                        .put("s_ytd", 0)
                        .put("s_order_cnt", 0)
                        .put("s_remote_cnt", 0)
                        .put("s_data", "stock");
                for (int d = 1; d <= 10; d++) {
                    s.put(String.format("s_dist_%02d", d), "dist" + d);
                }
                docs.add(KvBatchUpserter.doc(stock, DocumentKeys.tpccStock(wId, i), s));
            }
            return Flux.fromIterable(docs);
        }));
    }

    private static String randomLast(int c) {
        String[] s = {"BAR", "OUT", "ABE", "PRI", "PRES", "ESE", "ANTI", "CALY", "ATN", "EING"};
        int n = c % 1000;
        return s[n / 100] + s[(n / 10) % 10] + s[n % 10];
    }

    private void writeMetadata(Scope scope) {
        Collection meta = scope.collection(TpccSchema.METADATA);
        kv.upsertAll(List.of(KvBatchUpserter.doc(meta, DocumentKeys.tpccMetadata(), JsonObject.create()
                .put("warehouses", warehouses)
                .put("customers_per_district", customersPerDistrict)
                .put("items", itemCount))));
    }
}
