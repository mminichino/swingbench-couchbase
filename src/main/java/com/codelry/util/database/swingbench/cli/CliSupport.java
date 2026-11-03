package com.codelry.util.database.swingbench.cli;

import com.codelry.util.database.swingbench.config.ConfigLoader;
import com.codelry.util.database.swingbench.config.WorkloadConfig;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;

import java.nio.file.Path;

final class CliSupport {
    private CliSupport() {
    }

    static WorkloadConfig loadConfig(String path) throws Exception {
        return ConfigLoader.load(Path.of(path));
    }

    static CouchbaseSession connect(WorkloadConfig cfg) {
        return CouchbaseSession.connect(cfg.connection);
    }

    static void applyConnectionOverrides(WorkloadConfig cfg, String connectionString, String user,
                                         String password, String bucket, Boolean createBucket, Boolean tls) {
        if (connectionString != null) {
            cfg.connection.connectionString = connectionString;
        }
        if (user != null) {
            cfg.connection.username = user;
        }
        if (password != null) {
            cfg.connection.password = password;
        }
        if (bucket != null) {
            cfg.connection.bucket = bucket;
        }
        if (createBucket != null) {
            cfg.connection.createBucketIfMissing = createBucket;
        }
        if (tls != null) {
            cfg.connection.tls = tls;
        }
    }
}
