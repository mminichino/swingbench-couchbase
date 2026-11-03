package com.codelry.util.database.swingbench.cli;

import com.codelry.util.database.swingbench.config.WorkloadConfig;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.wizard.TpchDataGenerator;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.util.concurrent.Callable;

@Command(name = "tpchwizard", mixinStandardHelpOptions = true,
        description = "Create TPC-H Like schema, load scale data, and CBAS datasets")
public final class TpchWizard implements Callable<Integer> {

    @Option(names = {"-cs", "--connection"}, required = true)
    String connectionString;
    @Option(names = {"-u", "--user"}, defaultValue = "Administrator")
    String user;
    @Option(names = {"-p", "--password"}, required = true)
    String password;
    @Option(names = {"-b", "--bucket"}, defaultValue = "swingbench")
    String bucket;
    @Option(names = {"-scale", "--scale"}, defaultValue = "0.01", description = "TPC-H scale factor (SF)")
    double scale;
    @Option(names = {"-tc", "--threads"}, defaultValue = "4")
    int threads;
    @Option(names = {"--create-bucket"}, defaultValue = "true")
    boolean createBucket;
    @Option(names = {"--storage-backend"}, defaultValue = "magma")
    String storageBackend;

    public static void main(String[] args) {
        System.exit(new CommandLine(new TpchWizard()).execute(args));
    }

    @Override
    public Integer call() throws Exception {
        WorkloadConfig cfg = new WorkloadConfig();
        cfg.connection.connectionString = connectionString;
        cfg.connection.username = user;
        cfg.connection.password = password;
        cfg.connection.bucket = bucket;
        cfg.connection.createBucketIfMissing = createBucket;
        cfg.connection.storageBackend = storageBackend;
        try (CouchbaseSession session = CouchbaseSession.connect(cfg.connection)) {
            new TpchDataGenerator(session, scale, threads).run();
        }
        return 0;
    }
}
