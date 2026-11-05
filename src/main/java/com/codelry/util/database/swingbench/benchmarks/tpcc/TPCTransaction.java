package com.codelry.util.database.swingbench.benchmarks.tpcc;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.framework.SwingBenchTask;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.core.error.DocumentNotFoundException;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonArray;
import com.couchbase.client.java.json.JsonObject;

import java.util.Map;

public abstract class TPCTransaction extends SwingBenchTask {
    private static final Object LOCK = new Object();
    protected static volatile int maxWarehouseCount = 0;
    protected static volatile int maxCustomerId = TpccSchema.CUSTOMERS_PER_DISTRICT;
    protected static volatile int maxItemId = 1000;

    private static final String[] SYLLABLES = {
            "BAR", "OUT", "ABE", "PRI", "PRES", "ESE", "ANTI", "CALY", "ATN", "EING"
    };

    protected Scope tpccScope(Map<String, Object> params) {
        CouchbaseSession session = session(params);
        String scopeName = (String) params.getOrDefault(SCOPE, TpccSchema.SCOPE);
        if (scopeName == null || scopeName.isBlank()) {
            scopeName = TpccSchema.SCOPE;
        }
        return session.scope(scopeName);
    }

    protected void fetchWarehouseCount(Map<String, Object> params) throws SwingBenchException {
        if (maxWarehouseCount > 0) {
            return;
        }
        synchronized (LOCK) {
            if (maxWarehouseCount > 0) {
                return;
            }
            try {
                Scope scope = tpccScope(params);
                JsonObject meta = scope.collection(TpccSchema.METADATA)
                        .get(DocumentKeys.tpccMetadata()).contentAsObject();
                Number warehouses = meta.getNumber("warehouses");
                Number customers = meta.getNumber("customers_per_district");
                Number items = meta.getNumber("items");
                maxWarehouseCount = Math.max(1, warehouses == null ? 1 : warehouses.intValue());
                maxCustomerId = Math.max(1, customers == null
                        ? TpccSchema.CUSTOMERS_PER_DISTRICT : customers.intValue());
                maxItemId = Math.max(1, items == null ? 1000 : items.intValue());
            } catch (Exception e) {
                throw new SwingBenchException("TPC-C metadata is missing. Reload with tpccwizard.", e);
            }
        }
    }

    protected static String randomLastName(int num) {
        int n = Math.floorMod(num, 1000);
        return SYLLABLES[n / 100] + SYLLABLES[(n / 10) % 10] + SYLLABLES[n % 10];
    }

    /** Middle customer for a last name, matching the TPC-C non-uniform name lookup. */
    protected static int customerByLastName(Scope scope, int wId, int dId, String last, int fallback) {
        try {
            JsonArray matches = scope.collection(TpccSchema.CUSTOMER_BY_NAME)
                    .get(DocumentKeys.tpccCustomerName(wId, dId, last))
                    .contentAsObject()
                    .getArray("customers");
            if (matches == null || matches.isEmpty()) {
                return fallback;
            }
            return matches.getObject((matches.size() - 1) / 2).getInt("c_id");
        } catch (DocumentNotFoundException e) {
            return fallback;
        }
    }

    protected static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
