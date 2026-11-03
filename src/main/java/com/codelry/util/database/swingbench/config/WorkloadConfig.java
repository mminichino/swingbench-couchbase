package com.codelry.util.database.swingbench.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public class WorkloadConfig {
    public String name = "unnamed";
    public String comment = "";
    public ConnectionConfig connection = new ConnectionConfig();
    public LoadConfig load = new LoadConfig();
    public OutputConfig output = new OutputConfig();
    public Map<String, Object> environment = new LinkedHashMap<>();

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ConnectionConfig {
        public String connectionString = "couchbase://localhost";
        public String username = "Administrator";
        public String password = "password";
        public String bucket = "swingbench";
        public String scope;
        public boolean tls = false;
        public boolean createBucketIfMissing = false;
        public String storageBackend = "magma";
        public String durability = "NONE";
        public String analytics = "colocated";
        public int kvTimeoutSeconds = 10;
        public int queryTimeoutSeconds = 75;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class LoadConfig {
        public int users = 1;
        public int minDelayMs = 0;
        public int maxDelayMs = 0;
        public int interMinDelayMs = 0;
        public int interMaxDelayMs = 0;
        public int queryTimeoutSeconds = 55;
        public long maxTransactions = -1;
        public String runTime = "0:0";
        public String statsCollectionStart = "0:0";
        public String statsCollectionEnd = "0:0";
        public List<TransactionConfig> transactions = new ArrayList<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TransactionConfig {
        public String id;
        public String shortName;
        public String className;
        public int weight = 1;
        public boolean enabled = true;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OutputConfig {
        public String resultsFile = "results.json";
        public boolean verbose = false;
    }
}
