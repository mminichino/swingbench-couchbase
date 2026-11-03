package com.codelry.util.database.swingbench.framework;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

public final class MetricsCollector {
    private final long startNanos = System.nanoTime();
    private volatile long statsWindowStartNanos = startNanos;
    private volatile long statsWindowEndNanos = Long.MAX_VALUE;
    private final LongAdder completed = new LongAdder();
    private final LongAdder failed = new LongAdder();
    private final AtomicLong maxTpsSample = new AtomicLong();
    private final ConcurrentHashMap<String, TxStats> byTx = new ConcurrentHashMap<>();
    private final AtomicLong secondBucket = new AtomicLong(System.currentTimeMillis() / 1000);
    private final LongAdder secondCount = new LongAdder();

    public void setStatsWindow(long startOffsetMs, long endOffsetMs) {
        long base = startNanos;
        if (startOffsetMs > 0) {
            statsWindowStartNanos = base + startOffsetMs * 1_000_000L;
        }
        if (endOffsetMs > 0) {
            statsWindowEndNanos = base + endOffsetMs * 1_000_000L;
        }
    }

    public void record(String txId, String shortName, long latencyNanos, boolean success) {
        long now = System.nanoTime();
        if (now < statsWindowStartNanos || now > statsWindowEndNanos) {
            return;
        }
        if (success) {
            completed.increment();
        } else {
            failed.increment();
        }
        long sec = System.currentTimeMillis() / 1000;
        long prev = secondBucket.get();
        if (sec != prev) {
            if (secondBucket.compareAndSet(prev, sec)) {
                long sample = secondCount.sumThenReset();
                maxTpsSample.accumulateAndGet(sample, Math::max);
            }
        }
        if (success) {
            secondCount.increment();
        }
        byTx.computeIfAbsent(txId, k -> new TxStats(txId, shortName)).record(latencyNanos, success);
    }

    public long completed() {
        return completed.sum();
    }

    public long failed() {
        return failed.sum();
    }

    public double averageTps(long elapsedNanos) {
        double seconds = Math.max(0.001, elapsedNanos / 1_000_000_000.0);
        return completed.sum() / seconds;
    }

    public long maximumTransactionRate() {
        return Math.max(maxTpsSample.get(), secondCount.sum());
    }

    public long elapsedNanos() {
        return System.nanoTime() - startNanos;
    }

    public Map<String, Object> toOverview(String benchmarkName, String comment, String timeOfRun, String totalRunTime) {
        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("benchmarkName", benchmarkName);
        overview.put("comment", comment);
        overview.put("timeOfRun", timeOfRun);
        overview.put("totalRunTime", totalRunTime);
        overview.put("totalCompletedTransactions", completed.sum());
        overview.put("totalFailedTransactions", failed.sum());
        overview.put("averageTransactionsPerSecond",
                Math.round(averageTps(elapsedNanos()) * 100.0) / 100.0);
        overview.put("maximumTransactionRate", maximumTransactionRate());
        return overview;
    }

    public List<Map<String, Object>> transactionSummaries() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (TxStats s : byTx.values()) {
            list.add(s.summary());
        }
        list.sort(Comparator.comparing(m -> String.valueOf(m.get("id"))));
        return list;
    }

    public Map<String, TxStats> snapshot() {
        return Map.copyOf(byTx);
    }

    public static final class TxStats {
        private final String id;
        private final String shortName;
        private final LongAdder count = new LongAdder();
        private final LongAdder failed = new LongAdder();
        private final LongAdder totalLatencyNanos = new LongAdder();
        private final List<Long> samples = new ArrayList<>();
        private final Object lock = new Object();

        TxStats(String id, String shortName) {
            this.id = id;
            this.shortName = shortName;
        }

        void record(long latencyNanos, boolean success) {
            if (success) {
                count.increment();
                totalLatencyNanos.add(latencyNanos);
                synchronized (lock) {
                    if (samples.size() < 100_000) {
                        samples.add(latencyNanos);
                    }
                }
            } else {
                failed.increment();
            }
        }

        Map<String, Object> summary() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("shortName", shortName);
            long c = count.sum();
            m.put("count", c);
            m.put("failed", failed.sum());
            double avgMs = c == 0 ? 0 : (totalLatencyNanos.sum() / (double) c) / 1_000_000.0;
            m.put("avgResponseMs", Math.round(avgMs * 100.0) / 100.0);
            Map<String, Long> pct = new LinkedHashMap<>();
            synchronized (lock) {
                List<Long> sorted = new ArrayList<>(samples);
                sorted.sort(Long::compareTo);
                pct.put("p50", percentileMs(sorted, 0.50));
                pct.put("p90", percentileMs(sorted, 0.90));
                pct.put("p99", percentileMs(sorted, 0.99));
            }
            m.put("percentilesMs", pct);
            return m;
        }

        private static long percentileMs(List<Long> sortedNanos, double p) {
            if (sortedNanos.isEmpty()) {
                return 0;
            }
            int idx = Math.min(sortedNanos.size() - 1, (int) Math.floor(p * (sortedNanos.size() - 1)));
            return sortedNanos.get(idx) / 1_000_000L;
        }
    }
}
