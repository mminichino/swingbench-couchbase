package com.codelry.util.database.swingbench.cli;

import com.codelry.util.database.swingbench.benchmarks.tpcc.TpccSchema;
import com.codelry.util.database.swingbench.config.WorkloadConfig;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.wizard.TpccDataGenerator;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.util.concurrent.Callable;

@Command(name = "tpccwizard", mixinStandardHelpOptions = true, description = "Create and load TPC-C schema")
public final class TpccWizard implements Callable<Integer> {

    @Option(names = {"-cs", "--connection"}, required = true)
    String connectionString;

    @Option(names = {"-u", "--user"}, defaultValue = "Administrator")
    String user;

    @Option(names = {"-p", "--password"}, required = true)
    String password;

    @Option(names = {"-b", "--bucket"}, defaultValue = "swingbench")
    String bucket;

    @Option(names = {"--scope"}, defaultValue = TpccSchema.SCOPE)
    String scope;

    @Option(names = {"-w", "--warehouses"}, defaultValue = "1")
    int warehouses;

    @Option(names = {"-tc", "--threads"}, defaultValue = "4")
    int threads;

    @Option(names = {"--full-catalog"}, description = "Load 100000 items (slow)")
    boolean fullCatalog;

    @Option(names = {"--create-bucket"}, defaultValue = "true")
    boolean createBucket;

    @Option(names = {"--storage-backend"}, defaultValue = "magma")
    String storageBackend;

    public static void main(String[] args) {
        System.exit(new CommandLine(new TpccWizard()).execute(args));
    }

    @Override
    public Integer call() throws Exception {
        WorkloadConfig cfg = new WorkloadConfig();
        cfg.connection.connectionString = connectionString;
        cfg.connection.username = user;
        cfg.connection.password = password;
        cfg.connection.bucket = bucket;
        cfg.connection.scope = scope;
        cfg.connection.createBucketIfMissing = createBucket;
        cfg.connection.storageBackend = storageBackend;

        try (CouchbaseSession session = CouchbaseSession.connect(cfg.connection)) {
            new TpccDataGenerator(session, scope, warehouses, threads, fullCatalog).run();
        }
        return 0;
    }
}
