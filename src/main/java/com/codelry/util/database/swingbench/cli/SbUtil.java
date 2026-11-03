package com.codelry.util.database.swingbench.cli;

import com.codelry.util.database.swingbench.benchmarks.soe.SoeIndexes;
import com.codelry.util.database.swingbench.benchmarks.soe.SoeSchema;
import com.codelry.util.database.swingbench.benchmarks.tpcc.TpccSchema;
import com.codelry.util.database.swingbench.config.WorkloadConfig;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.couchbase.client.java.manager.collection.CollectionSpec;
import com.couchbase.client.java.manager.collection.ScopeSpec;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

@Command(name = "sbutil", mixinStandardHelpOptions = true, description = "Validate / repair Swingbench-Couchbase schemas")
public final class SbUtil implements Callable<Integer> {

    @Option(names = {"-cs", "--connection"}, required = true)
    String connectionString;

    @Option(names = {"-u", "--user"}, defaultValue = "Administrator")
    String user;

    @Option(names = {"-p", "--password"}, required = true)
    String password;

    @Option(names = {"-b", "--bucket"}, defaultValue = "swingbench")
    String bucket;

    @Option(names = {"--workload"}, required = true, description = "soe|tpcc|sh|tpcds|tpch")
    String workload;

    @Option(names = {"--rebuild-indexes"}, description = "Recreate recommended indexes")
    boolean rebuildIndexes;

    public static void main(String[] args) {
        System.exit(new CommandLine(new SbUtil()).execute(args));
    }

    @Override
    public Integer call() throws Exception {
        WorkloadConfig cfg = new WorkloadConfig();
        cfg.connection.connectionString = connectionString;
        cfg.connection.username = user;
        cfg.connection.password = password;
        cfg.connection.bucket = bucket;

        try (CouchbaseSession session = CouchbaseSession.connect(cfg.connection)) {
            return switch (workload.toLowerCase()) {
                case "soe" -> validate(session, SoeSchema.SCOPE, SoeSchema.COLLECTIONS, rebuildIndexes);
                case "tpcc" -> validate(session, TpccSchema.SCOPE, TpccSchema.COLLECTIONS, false);
                case "sh", "tpcds", "tpch" -> {
                    System.out.println("Analytics workload '" + workload + "': collections validation only (CBAS datasets via wizards).");
                    yield 0;
                }
                default -> {
                    System.err.println("Unknown workload: " + workload);
                    yield 2;
                }
            };
        }
    }

    private int validate(CouchbaseSession session, String scope, Set<String> expected, boolean rebuildSoe) {
        Set<String> scopes = session.bucket().collections().getAllScopes().stream()
                .map(ScopeSpec::name).collect(Collectors.toSet());
        if (!scopes.contains(scope)) {
            System.err.println("Missing scope: " + scope);
            return 1;
        }
        Set<String> existing = session.bucket().collections().getScope(scope).collections().stream()
                .map(CollectionSpec::name).collect(Collectors.toSet());
        int missing = 0;
        for (String c : expected) {
            if (!existing.contains(c)) {
                System.err.println("Missing collection: " + scope + "." + c);
                missing++;
            } else {
                System.out.println("OK " + scope + "." + c);
            }
        }
        if (rebuildSoe && "soe".equals(scope)) {
            SoeIndexes.createAll(session, session.connectionConfig().bucket, scope);
            System.out.println("SOE indexes rebuilt.");
        }
        return missing == 0 ? 0 : 1;
    }
}
