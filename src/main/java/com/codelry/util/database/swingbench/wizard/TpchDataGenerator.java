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
 * TPC-H like scale generator. Scale factor SF follows classic sizing (SF=1 ≈ full),
 * default SF=0.01 for practical local runs.
 */
public final class TpchDataGenerator {
    public static final String SCOPE = "tpch";
    public static final Set<String> COLLECTIONS = Set.of(
            "nation", "region", "part", "supplier", "partsupp", "customer", "orders", "lineitem"
    );

    private final CouchbaseSession session;
    private final double sf;
    private final KvBatchUpserter kv;

    public TpchDataGenerator(CouchbaseSession session, double scale, int threads) {
        this.session = session;
        this.sf = Math.max(0.001, scale);
        this.kv = new KvBatchUpserter(threads);
    }

    public void run() throws Exception {
        session.ensureScopeAndCollections(SCOPE, COLLECTIONS);
        Scope scope = session.scope(SCOPE);

        int nations = 25;
        int regions = 5;
        int parts = Math.max(200, (int) (200_000 * sf));
        int suppliers = Math.max(20, (int) (10_000 * sf));
        int customers = Math.max(150, (int) (150_000 * sf));
        int orders = Math.max(1500, (int) (1_500_000 * sf));
        int lineitems = orders * 4;

        System.out.printf("TPC-H generate SF=%.3f parts=%d suppliers=%d customers=%d orders=%d lineitems~=%d kvConcurrency=%d%n",
                sf, parts, suppliers, customers, orders, lineitems, kv.concurrency());

        loadRegionsNations(scope, regions, nations);
        loadParts(scope, parts);
        loadSuppliers(scope, suppliers, nations);
        loadPartsupp(scope, parts, suppliers);
        loadCustomers(scope, customers, nations);
        loadOrdersAndLineitems(scope, customers, parts, suppliers, orders);

        new AnalyticsDatasetSetup(session).setup(SCOPE, COLLECTIONS);
        System.out.println("TPC-H generation complete.");
    }

    private void loadRegionsNations(Scope scope, int regions, int nations) {
        Collection region = scope.collection("region");
        Collection nation = scope.collection("nation");
        String[] rnames = {"AFRICA", "AMERICA", "ASIA", "EUROPE", "MIDDLE EAST"};
        List<KvBatchUpserter.Doc> docs = new ArrayList<>();
        for (int i = 0; i < regions; i++) {
            docs.add(KvBatchUpserter.doc(region, "region::" + i, JsonObject.create()
                    .put("r_regionkey", i)
                    .put("r_name", rnames[i % rnames.length])
                    .put("r_comment", "region " + i)));
        }
        for (int i = 0; i < nations; i++) {
            docs.add(KvBatchUpserter.doc(nation, "nation::" + i, JsonObject.create()
                    .put("n_nationkey", i)
                    .put("n_name", "Nation#" + i)
                    .put("n_regionkey", i % regions)
                    .put("n_comment", "nation " + i)));
        }
        kv.upsertAll(docs);
    }

    private void loadParts(Scope scope, int parts) {
        Collection part = scope.collection("part");
        kv.upsertFlux(Flux.range(1, parts).map(i ->
                KvBatchUpserter.doc(part, "part::" + i, JsonObject.create()
                        .put("p_partkey", i)
                        .put("p_name", "part " + i)
                        .put("p_mfgr", "Manufacturer#" + (i % 5 + 1))
                        .put("p_brand", "Brand#" + (i % 25 + 1))
                        .put("p_type", "Type " + (i % 150))
                        .put("p_size", RandomGenerator.randomInteger(1, 50))
                        .put("p_container", "SM CASE")
                        .put("p_retailprice", Math.round(RandomGenerator.randomDouble(100, 2000) * 100.0) / 100.0)
                        .put("p_comment", "comment"))));
    }

    private void loadSuppliers(Scope scope, int suppliers, int nations) {
        Collection supplier = scope.collection("supplier");
        kv.upsertFlux(Flux.range(1, suppliers).map(i ->
                KvBatchUpserter.doc(supplier, "supplier::" + i, JsonObject.create()
                        .put("s_suppkey", i)
                        .put("s_name", "Supplier#" + i)
                        .put("s_address", i + " Supplier Ave")
                        .put("s_nationkey", RandomGenerator.randomInteger(0, nations - 1))
                        .put("s_phone", "11-111-111-" + i)
                        .put("s_acctbal", RandomGenerator.randomDouble(-999, 9999))
                        .put("s_comment", "comment"))));
    }

    private void loadPartsupp(Scope scope, int parts, int suppliers) {
        Collection ps = scope.collection("partsupp");
        int perPart = Math.min(4, suppliers);
        kv.upsertFlux(Flux.range(1, parts).concatMap(p ->
                Flux.range(1, perPart).map(s -> {
                    int sup = ((p + s) % suppliers) + 1;
                    return KvBatchUpserter.doc(ps, "partsupp::" + p + "::" + sup, JsonObject.create()
                            .put("ps_partkey", p)
                            .put("ps_suppkey", sup)
                            .put("ps_availqty", RandomGenerator.randomInteger(1, 9999))
                            .put("ps_supplycost", RandomGenerator.randomDouble(1, 1000))
                            .put("ps_comment", "ps"));
                })));
    }

    private void loadCustomers(Scope scope, int customers, int nations) {
        Collection customer = scope.collection("customer");
        String[] segs = {"AUTOMOBILE", "BUILDING", "FURNITURE", "HOUSEHOLD", "MACHINERY"};
        kv.upsertFlux(Flux.range(1, customers).map(i ->
                KvBatchUpserter.doc(customer, "customer::" + i, JsonObject.create()
                        .put("c_custkey", i)
                        .put("c_name", "Customer#" + i)
                        .put("c_address", i + " Cust St")
                        .put("c_nationkey", RandomGenerator.randomInteger(0, nations - 1))
                        .put("c_phone", "22-222-222-" + i)
                        .put("c_acctbal", RandomGenerator.randomDouble(-999, 9999))
                        .put("c_mktsegment", segs[i % segs.length])
                        .put("c_comment", "cust"))));
    }

    private void loadOrdersAndLineitems(Scope scope, int customers, int parts, int suppliers, int orders) {
        Collection orderColl = scope.collection("orders");
        Collection lineColl = scope.collection("lineitem");
        String[] priorities = {"1-URGENT", "2-HIGH", "3-MEDIUM", "4-NOT SPECIFIED", "5-LOW"};
        String[] flags = {"A", "N", "R"};
        String[] statuses = {"O", "F", "P"};
        LocalDate base = LocalDate.of(1992, 1, 1);

        kv.upsertFlux(Flux.range(1, orders).concatMap(okey -> {
            int cust = RandomGenerator.randomInteger(1, customers);
            LocalDate od = base.plusDays(RandomGenerator.randomInteger(0, 2500));
            int olCnt = RandomGenerator.randomInteger(1, 7);
            double total = 0;
            KvBatchUpserter.Doc[] docs = new KvBatchUpserter.Doc[olCnt + 1];
            for (int ln = 1; ln <= olCnt; ln++) {
                int part = RandomGenerator.randomInteger(1, parts);
                int supp = RandomGenerator.randomInteger(1, suppliers);
                double qty = RandomGenerator.randomInteger(1, 50);
                double price = RandomGenerator.randomDouble(100, 1000);
                double disc = RandomGenerator.randomDouble(0, 0.1);
                double tax = RandomGenerator.randomDouble(0, 0.08);
                total += price * qty;
                LocalDate ship = od.plusDays(RandomGenerator.randomInteger(1, 120));
                docs[ln - 1] = KvBatchUpserter.doc(lineColl, "lineitem::" + okey + "::" + ln, JsonObject.create()
                        .put("l_orderkey", okey)
                        .put("l_partkey", part)
                        .put("l_suppkey", supp)
                        .put("l_linenumber", ln)
                        .put("l_quantity", qty)
                        .put("l_extendedprice", Math.round(price * qty * 100.0) / 100.0)
                        .put("l_discount", Math.round(disc * 100.0) / 100.0)
                        .put("l_tax", Math.round(tax * 100.0) / 100.0)
                        .put("l_returnflag", flags[RandomGenerator.randomInteger(0, 2)])
                        .put("l_linestatus", RandomGenerator.randomInteger(0, 1) == 0 ? "O" : "F")
                        .put("l_shipdate", ship.toString())
                        .put("l_commitdate", od.plusDays(RandomGenerator.randomInteger(1, 90)).toString())
                        .put("l_receiptdate", ship.plusDays(RandomGenerator.randomInteger(1, 30)).toString())
                        .put("l_shipinstruct", "DELIVER IN PERSON")
                        .put("l_shipmode", "TRUCK")
                        .put("l_comment", "line"));
            }
            docs[olCnt] = KvBatchUpserter.doc(orderColl, "orders::" + okey, JsonObject.create()
                    .put("o_orderkey", okey)
                    .put("o_custkey", cust)
                    .put("o_orderstatus", statuses[RandomGenerator.randomInteger(0, 2)])
                    .put("o_totalprice", Math.round(total * 100.0) / 100.0)
                    .put("o_orderdate", od.toString())
                    .put("o_orderpriority", priorities[RandomGenerator.randomInteger(0, 4)])
                    .put("o_clerk", "Clerk#" + RandomGenerator.randomInteger(1, 1000))
                    .put("o_shippriority", 0)
                    .put("o_comment", "order"));
            return Flux.fromArray(docs);
        }));
    }
}
