package com.codelry.util.database.swingbench.framework;

import com.codelry.util.database.swingbench.config.WorkloadConfig;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class LoadRunner {
    private final WorkloadConfig config;
    private final CouchbaseSession session;
    private final MetricsCollector metrics = new MetricsCollector();
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicLong txRemaining = new AtomicLong(-1);

    public LoadRunner(WorkloadConfig config, CouchbaseSession session) {
        this.config = config;
        this.session = session;
    }

    public MetricsCollector metrics() {
        return metrics;
    }

    public void run() throws Exception {
        List<WeightedTask> tasks = loadTasks();
        if (tasks.isEmpty()) {
            throw new IllegalStateException("No enabled transactions in config");
        }

        int totalWeight = tasks.stream().mapToInt(t -> t.weight).sum();
        int users = Math.max(1, config.load.users);
        long runMillis = TimeFormats.parseToMillis(config.load.runTime);
        long maxTx = config.load.maxTransactions;
        if (maxTx > 0) {
            txRemaining.set(maxTx);
        }

        metrics.setStatsWindow(
                TimeFormats.parseToMillis(config.load.statsCollectionStart),
                TimeFormats.parseToMillis(config.load.statsCollectionEnd));

        Instant startedAt = Instant.now();
        long wallStart = System.currentTimeMillis();

        ExecutorService pool = Executors.newFixedThreadPool(users);
        for (int i = 0; i < users; i++) {
            pool.submit(() -> workerLoop(tasks, totalWeight));
        }

        if (runMillis > 0) {
            Thread.sleep(runMillis);
            running.set(false);
        } else if (maxTx <= 0) {
            // Interactive: run until stdin newline or forever with max tx unset — default 60s safety for non-TTY
            if (System.console() != null) {
                System.out.println("Hit Return to terminate run...");
                try {
                    //noinspection ResultOfMethodCallIgnored
                    System.in.read();
                } catch (Exception ignored) {
                }
                running.set(false);
            } else {
                Thread.sleep(60_000);
                running.set(false);
            }
        } else {
            while (txRemaining.get() > 0 && running.get()) {
                Thread.sleep(200);
            }
            running.set(false);
        }

        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.MINUTES);

        long elapsed = System.currentTimeMillis() - wallStart;
        writeResults(startedAt, elapsed);
        printSummary(elapsed);
    }

    private void workerLoop(List<WeightedTask> tasks, int totalWeight) {
        Map<String, Object> base = new HashMap<>();
        base.put(SwingBenchTask.SESSION, session);
        if (config.connection.scope != null) {
            base.put(SwingBenchTask.SCOPE, config.connection.scope);
        }
        base.put("thinkMinMs", config.load.minDelayMs);
        base.put("thinkMaxMs", config.load.maxDelayMs);
        base.putAll(config.environment);

        for (WeightedTask wt : tasks) {
            try {
                wt.task.init(base);
            } catch (Exception e) {
                System.err.println("Init failed for " + wt.task.getId() + ": " + e.getMessage());
            }
        }

        while (running.get()) {
            if (txRemaining.get() >= 0 && txRemaining.getAndDecrement() <= 0) {
                running.set(false);
                break;
            }
            WeightedTask chosen = pick(tasks, totalWeight);
            long start = System.nanoTime();
            boolean ok = true;
            try {
                Map<String, Object> params = new HashMap<>(base);
                chosen.task.execute(params);
            } catch (Exception e) {
                ok = false;
            }
            metrics.record(chosen.task.getId(), chosen.task.getShortName(), System.nanoTime() - start, ok);

            int interMin = config.load.interMinDelayMs;
            int interMax = config.load.interMaxDelayMs;
            if (interMax > 0 || interMin > 0) {
                int sleep = RandomGenerator.randomInteger(interMin, Math.max(interMin, interMax));
                if (sleep > 0) {
                    try {
                        Thread.sleep(sleep);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        for (WeightedTask wt : tasks) {
            wt.task.close();
        }
    }

    private WeightedTask pick(List<WeightedTask> tasks, int totalWeight) {
        int r = ThreadLocalRandom.current().nextInt(totalWeight);
        int acc = 0;
        for (WeightedTask t : tasks) {
            acc += t.weight;
            if (r < acc) {
                return t;
            }
        }
        return tasks.get(tasks.size() - 1);
    }

    private List<WeightedTask> loadTasks() throws Exception {
        List<WeightedTask> list = new ArrayList<>();
        for (WorkloadConfig.TransactionConfig tc : config.load.transactions) {
            if (!tc.enabled || tc.className == null || tc.className.isBlank()) {
                continue;
            }
            Class<?> clazz = Class.forName(tc.className);
            SwingBenchTask task = (SwingBenchTask) clazz.getDeclaredConstructor().newInstance();
            task.setId(tc.id);
            task.setShortName(tc.shortName);
            list.add(new WeightedTask(task, Math.max(1, tc.weight)));
        }
        return list;
    }

    private void writeResults(Instant startedAt, long elapsedMs) throws Exception {
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> results = new LinkedHashMap<>();
        results.put("overview", metrics.toOverview(
                config.name,
                config.comment,
                startedAt.toString(),
                TimeFormats.formatDuration(elapsedMs)));
        results.put("transactions", metrics.transactionSummaries());
        root.put("results", results);
        Path out = Path.of(config.output.resultsFile);
        Files.writeString(out, mapper.writeValueAsString(root));
        System.out.println("Saved results to " + out.toAbsolutePath());
    }

    private void printSummary(long elapsedMs) {
        System.out.printf("Completed=%d Failed=%d AvgTPS=%.2f Elapsed=%s%n",
                metrics.completed(),
                metrics.failed(),
                metrics.averageTps(elapsedMs * 1_000_000L),
                TimeFormats.formatDuration(elapsedMs));
    }

    private record WeightedTask(SwingBenchTask task, int weight) {
    }
}
