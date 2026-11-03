package com.codelry.util.database.swingbench.cli;

import com.codelry.util.database.swingbench.config.WorkloadConfig;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.LoadRunner;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.util.concurrent.Callable;

@Command(name = "charbench", mixinStandardHelpOptions = true,
        description = "Couchbase Swingbench character-mode load generator")
public final class CharBench implements Callable<Integer> {

    @Option(names = {"-c", "--config"}, description = "YAML workload config (default: configs/soe-client.yaml)")
    String configPath = "configs/soe-client.yaml";

    @Option(names = {"-cs", "--connection"}, description = "Override connection string")
    String connectionString;

    @Option(names = {"-u", "--user"}, description = "Override username")
    String user;

    @Option(names = {"-p", "--password"}, description = "Override password")
    String password;

    @Option(names = {"-b", "--bucket"}, description = "Override bucket")
    String bucket;

    @Option(names = {"-uc", "--users"}, description = "Override concurrent users")
    Integer users;

    @Option(names = {"-rt", "--runtime"}, description = "Override run time H:M:S")
    String runTime;

    @Option(names = {"-mt", "--max-transactions"}, description = "Stop after N transactions")
    Long maxTransactions;

    @Option(names = {"-r", "--results"}, description = "Results JSON file")
    String resultsFile;

    @Option(names = {"--create-bucket"}, description = "Create bucket if missing", negatable = true)
    Boolean createBucket;

    public static void main(String[] args) {
        int code = new CommandLine(new CharBench()).execute(args);
        System.exit(code);
    }

    @Override
    public Integer call() throws Exception {
        WorkloadConfig cfg = CliSupport.loadConfig(configPath);
        CliSupport.applyConnectionOverrides(cfg, connectionString, user, password, bucket, createBucket, null);
        if (users != null) {
            cfg.load.users = users;
        }
        if (runTime != null) {
            cfg.load.runTime = runTime;
        }
        if (maxTransactions != null) {
            cfg.load.maxTransactions = maxTransactions;
        }
        if (resultsFile != null) {
            cfg.output.resultsFile = resultsFile;
        }

        System.out.println("Swingbench-Couchbase charbench");
        System.out.println("Benchmark: " + cfg.name);
        try (CouchbaseSession session = CliSupport.connect(cfg)) {
            new LoadRunner(cfg, session).run();
        }
        return 0;
    }
}
