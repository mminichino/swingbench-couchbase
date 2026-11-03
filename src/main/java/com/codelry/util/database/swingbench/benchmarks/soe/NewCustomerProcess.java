package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.Counters;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.codelry.util.database.swingbench.util.SeedData;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

public class NewCustomerProcess extends OrderEntryProcess {
    private static List<String> firstNames;
    private static List<String> lastNames;
    private static List<String> towns;
    private static List<String> counties;
    private static List<String> countries;
    private static List<String> nls;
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
                nls = SeedData.loadLines("data/nls.txt");
            }
        }
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        CouchbaseSession session = session(params);
        Scope scope = soeScope(params);
        Counters ctr = counters(scope);

        String first = RandomGenerator.pick(firstNames);
        String last = RandomGenerator.pick(lastNames);
        String town = RandomGenerator.pick(towns);
        String county = RandomGenerator.pick(counties);
        String country = RandomGenerator.pick(countries);
        String nlsEntry = RandomGenerator.pick(nls);
        final String lang;
        final String territory;
        if (nlsEntry != null && nlsEntry.contains(",")) {
            String[] parts = nlsEntry.split(",", 2);
            lang = parts[0].trim();
            territory = parts[1].trim();
        } else {
            lang = "US";
            territory = "AMERICA";
        }

        long custId = ctr.next(Counters.CUSTOMER_SEQ);
        long addressId = ctr.next(Counters.ADDRESS_SEQ);
        long cardId = ctr.next(Counters.CARD_SEQ);
        Instant now = Instant.now();
        Instant dob = now.minus(RandomGenerator.randomInteger(18, 65) * 365L, ChronoUnit.DAYS);
        Instant since = now.minus(RandomGenerator.randomInteger(1, 4) * 365L, ChronoUnit.DAYS);
        Instant expiry = now.plus(RandomGenerator.randomInteger(365, 1460), ChronoUnit.DAYS);

        try {
            session.cluster().transactions().run(ctx -> {
                JsonObject customer = JsonObject.create()
                        .put("customer_id", custId)
                        .put("cust_first_name", first)
                        .put("cust_last_name", last)
                        .put("nls_language", lang)
                        .put("nls_territory", territory)
                        .put("credit_limit", RandomGenerator.randomInteger(MIN_CREDITLIMIT, MAX_CREDITLIMIT))
                        .put("cust_email", first + "." + last + "@example.com")
                        .put("account_mgr_id", RandomGenerator.randomInteger(MIN_SALESID, MAX_SALESID))
                        .put("customer_since", since.toString())
                        .put("customer_class", "Ocasional")
                        .put("suggestions", "Music")
                        .put("dob", dob.toString())
                        .put("mailshot", "Y")
                        .put("partner_mailshot", "N")
                        .put("preferred_address", addressId)
                        .put("preferred_card", cardId);
                ctx.insert(scope.collection(SoeSchema.CUSTOMERS), DocumentKeys.customer(custId), customer);

                JsonObject address = JsonObject.create()
                        .put("address_id", addressId)
                        .put("customer_id", custId)
                        .put("date_created", now.toString())
                        .put("house_no_or_name", String.valueOf(RandomGenerator.randomInteger(1, HOUSE_NO_RANGE)))
                        .put("street_name", "Street Name")
                        .put("town", town)
                        .put("county", county)
                        .put("country", country)
                        .put("post_code", "Postcode")
                        .putNull("zip_code");
                ctx.insert(scope.collection(SoeSchema.ADDRESSES), DocumentKeys.address(addressId), address);

                JsonObject card = JsonObject.create()
                        .put("card_id", cardId)
                        .put("customer_id", custId)
                        .put("card_type", "Visa (Debit)")
                        .put("card_number", RandomGenerator.randomLong(1_111_111_111L, 9_999_999_999L))
                        .put("expiry_date", expiry.toString())
                        .put("is_valid", "Y")
                        .put("security_code", RandomGenerator.randomInteger(1111, 9999));
                ctx.insert(scope.collection(SoeSchema.CARD_DETAILS), DocumentKeys.card(cardId), card);
            });
            logon(scope, custId);
            getCustomerDetails(scope, custId);
            // Extend random range for subsequent txns in this JVM
            if (custId > MAX_CUSTID) {
                MAX_CUSTID = custId;
            }
        } catch (Exception e) {
            throw new SwingBenchException(e);
        }
    }
}
