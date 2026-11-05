package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.CasUpdate;
import com.codelry.util.database.swingbench.keys.Counters;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.codelry.util.database.swingbench.util.SeedData;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonArray;
import com.couchbase.client.java.json.JsonObject;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public class UpdateCustomerDetails extends OrderEntryProcess {
    private static List<String> firstNames;
    private static List<String> lastNames;
    private static List<String> towns;
    private static List<String> counties;
    private static List<String> countries;
    private static final Object LOCK = new Object();

    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        loadMetadata(params);
        synchronized (LOCK) {
            if (firstNames == null) {
                firstNames = SeedData.loadLines("data/lowerfirstnames.txt");
                lastNames = SeedData.loadLines("data/lowerlastnames.txt");
                towns = SeedData.loadLines("data/towns.txt");
                counties = SeedData.loadLines("data/counties.txt");
                countries = SeedData.loadLines("data/countries.txt");
            }
        }
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        Scope scope = soeScope(params);
        String first = RandomGenerator.pick(firstNames);
        String last = RandomGenerator.pick(lastNames);
        List<Long> matches = getCustomerDetailsByName(session, scope, first, last);
        if (matches.isEmpty()) {
            return;
        }
        long custId = matches.get(0);
        long addressId = counters(scope).next(Counters.ADDRESS_SEQ);
        Instant now = Instant.now();
        JsonObject address = JsonObject.create()
                .put("address_id", addressId)
                .put("customer_id", custId)
                .put("date_created", now.toString())
                .put("house_no_or_name", String.valueOf(RandomGenerator.randomInteger(1, HOUSE_NO_RANGE)))
                .put("street_name", "Street Name")
                .put("town", RandomGenerator.pick(towns))
                .put("county", RandomGenerator.pick(counties))
                .put("country", RandomGenerator.pick(countries))
                .put("post_code", "Postcode")
                .putNull("zip_code");
        try {
            CasUpdate.update(scope.collection(SoeSchema.CUSTOMERS), DocumentKeys.customer(custId), cust -> {
                JsonArray addresses = cust.getArray("addresses");
                if (addresses == null) {
                    addresses = JsonArray.create();
                    cust.put("addresses", addresses);
                }
                addresses.add(address);
                cust.put("preferred_address", addressId);
            });
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }
}
