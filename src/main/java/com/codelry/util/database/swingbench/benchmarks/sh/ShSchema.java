package com.codelry.util.database.swingbench.benchmarks.sh;

import java.util.Set;

public final class ShSchema {
    public static final String SCOPE = "sh";
    public static final String CHANNELS = "channels";
    public static final String COUNTRIES = "countries";
    public static final String CUSTOMERS = "customers";
    public static final String PROMOTIONS = "promotions";
    public static final String PRODUCTS = "products";
    public static final String TIMES = "times";
    public static final String SALES = "sales";
    public static final String SUPPLEMENTARY_DEMOGRAPHICS = "supplementary_demographics";

    public static final Set<String> COLLECTIONS = Set.of(
            CHANNELS, COUNTRIES, CUSTOMERS, PROMOTIONS, PRODUCTS, TIMES, SALES, SUPPLEMENTARY_DEMOGRAPHICS
    );

    private ShSchema() {
    }
}
