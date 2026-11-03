package com.codelry.util.database.swingbench.analytics;

import java.util.ArrayList;
import java.util.List;

public final class StatementDef {
    public String id;
    public String name;
    public String shortName;
    public String sql;
    public boolean enabled = true;
    public List<ParameterDef> parameters = new ArrayList<>();

    public static final class ParameterDef {
        public String id;
        public String datatype = "string";
        public boolean quoteString = true;
        public Integer startValue;
        public Integer endValue;
        public List<String> enumerationValues = new ArrayList<>();
    }
}
