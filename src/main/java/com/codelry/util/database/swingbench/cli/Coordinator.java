package com.codelry.util.database.swingbench.cli;

import com.codelry.util.database.swingbench.config.WorkloadConfig;
import com.codelry.util.database.swingbench.connection.CouchbaseSession;
import com.codelry.util.database.swingbench.framework.LoadRunner;
import com.codelry.util.database.swingbench.framework.MetricsCollector;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Multi-host coordinator. Modes:
 * <ul>
 *   <li>{@code --serve}: accept worker connections and broadcast START/STOP</li>
 *   <li>{@code --worker host:port}: connect to coordinator, wait for START, run load</li>
 *   <li>default: local fan-out of N LoadRunner processes sharing the YAML config</li>
 * </ul>
 */
@Command(name = "coordinator", mixinStandardHelpOptions = true,
        description = "Multi-host / multi-process load coordination")
public final class Coordinator implements Callable<Integer> {

    @Option(names = {"-c", "--config"}, required = true)
    String configPath;

    @Option(names = {"--serve"}, description = "Run coordinator server")
    boolean serve;

    @Option(names = {"--worker"}, description = "Run as worker connecting to host:port")
    String workerOf;

    @Option(names = {"--port"}, defaultValue = "9999")
    int port;

    @Option(names = {"--workers"}, defaultValue = "1", description = "Local fan-out worker count")
    int localWorkers;

    @Option(names = {"-cs", "--connection"})
    String connectionString;

    @Option(names = {"-u", "--user"})
    String user;

    @Option(names = {"-p", "--password"})
    String password;

    @Option(names = {"-b", "--bucket"})
    String bucket;

    public static void main(String[] args) {
        System.exit(new CommandLine(new Coordinator()).execute(args));
    }

    @Override
    public Integer call() throws Exception {
        WorkloadConfig cfg = CliSupport.loadConfig(configPath);
        CliSupport.applyConnectionOverrides(cfg, connectionString, user, password, bucket, null, null);

        if (serve) {
            return runServer();
        }
        if (workerOf != null) {
            return runWorker(cfg);
        }
        return runLocalFanOut(cfg);
    }

    private int runServer() throws Exception {
        System.out.println("Coordinator listening on port " + port);
        try (ServerSocket server = new ServerSocket(port)) {
            List<Socket> clients = new ArrayList<>();
            ExecutorService accept = Executors.newSingleThreadExecutor();
            accept.submit(() -> {
                try {
                    while (!server.isClosed()) {
                        Socket s = server.accept();
                        synchronized (clients) {
                            clients.add(s);
                        }
                        System.out.println("Worker connected: " + s.getRemoteSocketAddress());
                    }
                } catch (Exception ignored) {
                }
            });
            System.out.println("Press Enter to START workers...");
            //noinspection ResultOfMethodCallIgnored
            System.in.read();
            broadcast(clients, "START");
            System.out.println("Press Enter to STOP workers...");
            //noinspection ResultOfMethodCallIgnored
            System.in.read();
            broadcast(clients, "STOP");
            accept.shutdownNow();
            synchronized (clients) {
                for (Socket s : clients) {
                    s.close();
                }
            }
        }
        return 0;
    }

    private void broadcast(List<Socket> clients, String msg) {
        synchronized (clients) {
            for (Socket s : clients) {
                try {
                    PrintWriter out = new PrintWriter(s.getOutputStream(), true);
                    out.println(msg);
                } catch (Exception e) {
                    System.err.println("Broadcast failed: " + e.getMessage());
                }
            }
        }
    }

    private int runWorker(WorkloadConfig cfg) throws Exception {
        String[] hp = workerOf.split(":");
        String host = hp[0];
        int p = hp.length > 1 ? Integer.parseInt(hp[1]) : port;
        AtomicBoolean stop = new AtomicBoolean(false);
        CountDownLatch started = new CountDownLatch(1);

        try (Socket socket = new Socket(host, p);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             CouchbaseSession session = CliSupport.connect(cfg)) {
            System.out.println("Worker connected to " + host + ":" + p + ", waiting for START");
            Thread runner = new Thread(() -> {
                try {
                    started.await();
                    if (!stop.get()) {
                        new LoadRunner(cfg, session).run();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }, "coord-worker-runner");
            runner.start();

            String line;
            while ((line = in.readLine()) != null) {
                if ("START".equalsIgnoreCase(line)) {
                    started.countDown();
                } else if ("STOP".equalsIgnoreCase(line)) {
                    stop.set(true);
                    System.out.println("STOP received");
                    break;
                }
            }
            runner.join(TimeUnit.MINUTES.toMillis(5));
        }
        return 0;
    }

    private int runLocalFanOut(WorkloadConfig cfg) throws Exception {
        int workers = Math.max(1, localWorkers);
        int users = Math.max(workers, cfg.load.users);
        int per = Math.max(1, users / workers);
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        List<Future<MetricsCollector>> futures = new ArrayList<>();
        for (int i = 0; i < workers; i++) {
            WorkloadConfig copy = CliSupport.loadConfig(configPath);
            CliSupport.applyConnectionOverrides(copy, connectionString, user, password, bucket, null, null);
            copy.load.users = per;
            copy.output.resultsFile = "results-worker-" + i + ".json";
            futures.add(pool.submit(() -> {
                try (CouchbaseSession session = CliSupport.connect(copy)) {
                    LoadRunner runner = new LoadRunner(copy, session);
                    runner.run();
                    return runner.metrics();
                }
            }));
        }
        long completed = 0;
        long failed = 0;
        for (Future<MetricsCollector> f : futures) {
            MetricsCollector m = f.get();
            completed += m.completed();
            failed += m.failed();
        }
        pool.shutdown();
        pool.awaitTermination(1, TimeUnit.MINUTES);

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("benchmarkName", cfg.name + " (coordinator local fan-out)");
        overview.put("workers", workers);
        overview.put("totalCompletedTransactions", completed);
        overview.put("totalFailedTransactions", failed);
        Path out = Path.of("results-coordinator.json");
        new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT)
                .writeValue(out.toFile(), Map.of("results", Map.of("overview", overview)));
        System.out.println("Aggregated results written to " + out.toAbsolutePath());
        System.out.printf("Completed=%d Failed=%d%n", completed, failed);
        return 0;
    }
}
