package com.codelry.util.database.swingbench.benchmarks.tpcc;

import java.util.Set;

public final class TpccSchema {
    public static final String SCOPE = "tpcc";
    public static final String WAREHOUSE = "warehouse";
    public static final String DISTRICT = "district";
    public static final String CUSTOMER = "customer";
    public static final String HISTORY = "history";
    /** Per-district new-order head ({@code oldest}, {@code next}), not one document per order. */
    public static final String NEW_ORDER = "new_order";
    public static final String ORDERS = "orders";
    public static final String ITEM = "item";
    public static final String STOCK = "stock";
    /** Static {@code c_w_id}/{@code c_d_id}/{@code c_last} → customers ordered by {@code c_first}. */
    public static final String CUSTOMER_BY_NAME = "customer_by_name";
    public static final String METADATA = "metadata";

    public static final Set<String> COLLECTIONS = Set.of(
            WAREHOUSE, DISTRICT, CUSTOMER, HISTORY, NEW_ORDER, ORDERS, ITEM, STOCK,
            CUSTOMER_BY_NAME, METADATA
    );

    public static final int DISTRICTS_PER_WAREHOUSE = 10;
    public static final int CUSTOMERS_PER_DISTRICT = 3000;
    public static final int MAX_ITEMS = 100_000;

    private TpccSchema() {
    }
}
