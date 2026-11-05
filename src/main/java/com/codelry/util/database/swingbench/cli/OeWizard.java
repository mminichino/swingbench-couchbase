package com.codelry.util.database.swingbench.cli;

import com.codelry.util.database.swingbench.benchmarks.soe.SoeSchema;
import com.codelry.util.database.swingbench.config.WorkloadConfig;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.wizard.SoeDataGenerator;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.util.concurrent.Callable;

@Command(name = "oewizard", mixinStandardHelpOptions = true, description = "Create and load SOE schema")
public final class OeWizard implements Callable<Integer> {

    @Option(names = {"-cs", "--connection"}, required = true)
    String connectionString;

    @Option(names = {"-u", "--user"}, defaultValue = "Administrator")
    String user;

    @Option(names = {"-p", "--password"}, required = true)
    String password;

    @Option(names = {"-b", "--bucket"}, defaultValue = "swingbench")
    String bucket;

    @Option(names = {"--scope"}, defaultValue = SoeSchema.SCOPE)
    String scope;

    @Option(names = {"-scale", "--scale"}, defaultValue = "1", description = "Scale factor (SOE 2.0: 1,000,000 customers at scale 1)")
    int scale;

    @Option(names = {"-tc", "--threads"}, defaultValue = "4")
    int threads;

    @Option(names = {"--create-bucket"}, defaultValue = "true")
    boolean createBucket;

    @Option(names = {"--storage-backend"}, defaultValue = "magma")
    String storageBackend;

    public static void main(String[] args) {
        System.exit(new CommandLine(new OeWizard()).execute(args));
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

        long connectStart = System.nanoTime();
        try (CouchbaseSession session = CouchbaseSession.connect(cfg.connection)) {
            long connectionNanos = System.nanoTime() - connectStart;
            new SoeDataGenerator(session, scope, scale, threads).run(connectionNanos);
        }
        return 0;
    }
}
