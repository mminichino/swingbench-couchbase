package com.codelry.util.database.swingbench.wizard;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;

import java.util.Set;

/**
 * Creates operational collections and local Analytics datasets for OLAP scopes.
 */
public final class AnalyticsDatasetSetup {
    private final CouchbaseSession session;

    public AnalyticsDatasetSetup(CouchbaseSession session) {
        this.session = session;
    }

    public void setup(String scope, Set<String> collections) {
        session.ensureScopeAndCollections(scope, collections);
        String bucket = session.connectionConfig().bucket;
        // Local link / dataset creation — CBAS on same cluster
        try {
            session.cluster().analyticsQuery(
                    "CREATE ANALYTICS SCOPE `" + bucket + "`.`" + scope + "` IF NOT EXISTS");
        } catch (Exception e) {
            System.err.println("Analytics scope note: " + e.getMessage());
        }
        for (String coll : collections) {
            try {
                String ds = "CREATE DATASET IF NOT EXISTS `" + bucket + "`.`" + scope + "`.`" + coll
                        + "` ON `" + bucket + "`.`" + scope + "`.`" + coll + "`";
                session.cluster().analyticsQuery(ds);
                System.out.println("Analytics dataset OK: " + scope + "." + coll);
            } catch (Exception e) {
                System.err.println("Analytics dataset " + coll + ": " + e.getMessage());
            }
        }
        try {
            session.cluster().analyticsQuery("CONNECT LINK Local");
        } catch (Exception e) {
            System.err.println("CONNECT LINK Local: " + e.getMessage());
        }
    }
}
