package com.codelry.util.database.swingbench.benchmarks.tpcc;

import java.util.Set;

public final class TpccSchema {
    public static final String SCOPE = "tpcc";
    public static final String WAREHOUSE = "warehouse";
    public static final String DISTRICT = "district";
    public static final String CUSTOMER = "customer";
    public static final String HISTORY = "history";
    public static final String NEW_ORDER = "new_order";
    public static final String ORDERS = "orders";
    public static final String ORDER_LINE = "order_line";
    public static final String ITEM = "item";
    public static final String STOCK = "stock";

    public static final Set<String> COLLECTIONS = Set.of(
            WAREHOUSE, DISTRICT, CUSTOMER, HISTORY, NEW_ORDER, ORDERS, ORDER_LINE, ITEM, STOCK
    );

    public static final int DISTRICTS_PER_WAREHOUSE = 10;
    public static final int CUSTOMERS_PER_DISTRICT = 3000;
    public static final int MAX_ITEMS = 100_000;

    private TpccSchema() {
    }
}
