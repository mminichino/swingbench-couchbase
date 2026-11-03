package com.codelry.util.database.swingbench.benchmarks.soe;

import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.couchbase.client.java.Scope;

import java.util.Map;

public class BrowseProducts extends OrderEntryProcess {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        loadMetadata(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        Scope scope = soeScope(params);
        // Faithful to Swingbench: customer_id = 0 lookup (may miss)
        getCustomerDetails(scope, 0);
        int browses = RandomGenerator.randomInteger(1, MAX_BROWSE_CATEGORY);
        for (int i = 0; i < browses; i++) {
            getProductDetailsById(scope, RandomGenerator.randomInteger(MIN_PROD_ID, MAX_PROD_ID));
            thinkSleep(params);
        }
    }
}
