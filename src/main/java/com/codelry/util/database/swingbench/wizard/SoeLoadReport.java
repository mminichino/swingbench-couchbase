package com.codelry.util.database.swingbench.wizard;

import com.codelry.util.database.swingbench.benchmarks.soe.SoeSchema;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.ConsoleStyle;
import com.codelry.util.database.swingbench.framework.TextTable;
import com.codelry.util.database.swingbench.framework.TimeFormats;
import com.codelry.util.database.swingbench.keys.Counters;
import com.couchbase.client.java.manager.collection.CollectionSpec;
import com.couchbase.client.java.manager.query.QueryIndex;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Swingbench-style end-of-wizard summary. Couchbase has collections, GSI indexes, and
 * counters in place of Oracle tables, views, sequences, and PL/SQL.
 */
public final class SoeLoadReport {
    private SoeLoadReport() {
    }

    public static void print(CouchbaseSession session, String scope,
                             long connectionNanos, long dataNanos, long indexNanos,
                             long documents, long batches) {
        long totalNanos = connectionNanos + dataNanos + indexNanos;
        double dataSeconds = Math.max(0.001, dataNanos / 1_000_000_000.0);
        long perSec = Math.round(documents / dataSeconds);

        TextTable.print("Data Generation Runtime Metrics", List.of(
                new String[]{"Connection Time", TimeFormats.formatDurationMillis(connectionNanos / 1_000_000L)},
                new String[]{"Data Generation Time", TimeFormats.formatDurationMillis(dataNanos / 1_000_000L)},
                new String[]{"Index Creation Time", TimeFormats.formatDurationMillis(indexNanos / 1_000_000L)},
                new String[]{"Total Run Time", TimeFormats.formatDurationMillis(totalNanos / 1_000_000L)},
                new String[]{"Documents Upserted per sec", TimeFormats.formatCount(perSec)},
                new String[]{"Documents Upserted", TimeFormats.formatCount(documents)},
                new String[]{"Reactive KV Batches", TimeFormats.formatCount(batches)}
        ));

        ConsoleStyle.println("");
        ConsoleStyle.println(ConsoleStyle.bold("Validation Report"));

        Set<String> collections = session.bucket().collections().getScope(scope).collections().stream()
                .map(CollectionSpec::name)
                .collect(Collectors.toSet());
        List<String> missing = SoeSchema.COLLECTIONS.stream()
                .filter(name -> !collections.contains(name))
                .sorted()
                .toList();

        List<String> indexes = session.cluster().queryIndexes().getAllIndexes(session.connectionConfig().bucket).stream()
                .filter(ix -> scope.equals(ix.scopeName().orElse("")))
                .map(SoeLoadReport::indexLabel)
                .distinct()
                .sorted()
                .toList();

        if (missing.isEmpty()) {
            ConsoleStyle.println(ConsoleStyle.boldGreen("The schema appears to have been created successfully."));
        } else {
            ConsoleStyle.println(ConsoleStyle.red("The schema is missing collections: " + String.join(", ", missing)));
        }
        ConsoleStyle.println("");
        ConsoleStyle.println(ConsoleStyle.bold("Valid Objects"));
        ConsoleStyle.println("Valid Collections : " + quoteUpper(SoeSchema.COLLECTIONS.stream().sorted().toList()));
        ConsoleStyle.println("Valid Indexes : " + quote(indexes));
        ConsoleStyle.println("Valid Counters : " + quoteUpper(List.of(
                Counters.CUSTOMER_SEQ, Counters.ADDRESS_SEQ, Counters.CARD_SEQ,
                Counters.ORDERS_SEQ, Counters.LOGON_SEQ)));
        ConsoleStyle.println(ConsoleStyle.boldGreen("Schema Created"));
    }

    private static String indexLabel(QueryIndex index) {
        String name = index.name();
        if ("#primary".equals(name)) {
            return index.collectionName().orElse("default") + ".#primary";
        }
        return name;
    }

    private static String quoteUpper(List<String> names) {
        return names.stream()
                .sorted(Comparator.naturalOrder())
                .map(n -> "'" + n.toUpperCase(Locale.ROOT) + "'")
                .collect(Collectors.joining(","));
    }

    private static String quote(List<String> names) {
        if (names.isEmpty()) {
            return "(none)";
        }
        List<String> copy = new ArrayList<>(names);
        copy.sort(Comparator.naturalOrder());
        return copy.stream().map(n -> "'" + n + "'").collect(Collectors.joining(","));
    }
}
