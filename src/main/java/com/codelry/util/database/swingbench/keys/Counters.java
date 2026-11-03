package com.codelry.util.database.swingbench.keys;

import com.couchbase.client.java.Collection;
import com.couchbase.client.java.kv.IncrementOptions;

import java.time.Duration;

/**
 * Atomic counters stored in a dedicated collection (document id = counter name).
 */
public final class Counters {
    public static final String CUSTOMER_SEQ = "customer_seq";
    public static final String ADDRESS_SEQ = "address_seq";
    public static final String CARD_SEQ = "card_details_seq";
    public static final String ORDERS_SEQ = "orders_seq";
    public static final String LOGON_SEQ = "logon_seq";

    private final Collection counters;

    public Counters(Collection counters) {
        this.counters = counters;
    }

    public long next(String name) {
        return counters.binary().increment(name, IncrementOptions.incrementOptions()
                .delta(1)
                .initial(1)
                .timeout(Duration.ofSeconds(5))).content();
    }

    public void ensure(String name, long initial) {
        try {
            counters.binary().increment(name, IncrementOptions.incrementOptions()
                    .delta(0)
                    .initial(initial)
                    .timeout(Duration.ofSeconds(5)));
        } catch (Exception ignored) {
            // race on create is fine
        }
    }
}
