package com.codelry.util.database.swingbench.benchmarks.soe;

import java.util.Set;

public final class SoeSchema {
    public static final String SCOPE = "soe";

    public static final String CUSTOMERS = "customers";
    public static final String ADDRESSES = "addresses";
    public static final String CARD_DETAILS = "card_details";
    public static final String ORDERS = "orders";
    public static final String ORDER_ITEMS = "order_items";
    public static final String INVENTORIES = "inventories";
    public static final String PRODUCT_INFORMATION = "product_information";
    public static final String PRODUCT_DESCRIPTIONS = "product_descriptions";
    public static final String CATEGORIES = "categories";
    public static final String WAREHOUSES = "warehouses";
    public static final String LOGON = "logon";
    public static final String ORDERENTRY_METADATA = "orderentry_metadata";
    public static final String COUNTERS = "counters";

    /**
     * Addresses and cards are embedded on the customer. Order lines are embedded on the order.
     * The old collection names stay available for documentation only.
     */
    public static final Set<String> COLLECTIONS = Set.of(
            CUSTOMERS, ORDERS, INVENTORIES,
            PRODUCT_INFORMATION, PRODUCT_DESCRIPTIONS, CATEGORIES, WAREHOUSES, LOGON,
            ORDERENTRY_METADATA, COUNTERS
    );

    private SoeSchema() {
    }
}
