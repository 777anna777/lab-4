package ua.kpi.comsys.vthreads;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

public final class PerformanceBenchmarkMain {
    private static final int WARMUP = 1_000;
    private static final int REQUESTS = 10_000;
    private static final long SEED = 20261130L;
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    private record Metrics(String model, double seconds, double throughput, double p50,
                           double p95, double p99, int peakThreads, double heapMb) {}

    public static void main(String[] args) throws Exception {
        boolean timer = args.length > 0 && args[args.length - 1].equals("--async-timer");
        int countArgs = args.length - (timer ? 1 : 0);
        if (countArgs != 0 && countArgs != 2)
            throw new IllegalArgumentException("Usage: PerformanceBenchmarkMain [warmup requests] [--async-timer]");
        int warmup = countArgs == 0 ? WARMUP : Integer.parseInt(args[0]);
        int requests = countArgs == 0 ? REQUESTS : Integer.parseInt(args[1]);
        if (warmup < 1 || requests < 1) throw new IllegalArgumentException("Counts must be positive");
        List<SearchQuery> warmQueries = queries(warmup, 0);
        List<SearchQuery> testQueries = queries(requests, warmup);
        System.out.printf("Java %s | CPU %d | Warm-up %,d | Measurement %,d%n",
                System.getProperty("java.version"), Runtime.getRuntime().availableProcessors(), warmup, requests);
        List<Metrics> results = new ArrayList<>();
        results.add(benchmark("ThreadPool", ThreadPoolAggregator::new, warmQueries, testQueries));
        results.add(benchmark(timer ? "CF (async timer)" : "CompletableFuture",
                sim -> new CompletableFutureAggregator(sim, timer), warmQueries, testQueries));
        results.add(benchmark("Virtual Threads", VirtualThreadAggregator::new, warmQueries, testQueries));
        System.out.println("\nComparative report (latency in ms, heap in MiB):");
        System.out.printf("%-19s %10s %12s %12s %12s %12s %9s %12s%n",
                "Model", "Total(s)", "ops/sec", "p50", "p95", "p99", "Peak JVM", "Heap end");
        for (Metrics m : results) {
            System.out.printf(Locale.ROOT, "%-19s %10.3f %12.2f %12.2f %12.2f %12.2f %9d %12.2f%n",
                    m.model(), m.seconds(), m.throughput(), m.p50(), m.p95(), m.p99(), m.peakThreads(), m.heapMb());
        }
    }

    private static Metrics benchmark(String name, Function<ProviderSimulator, ManagedAggregator> factory,
                                     List<SearchQuery> warmQueries, List<SearchQuery> testQueries) throws Exception {
        System.out.println("\n" + name + ": warm-up...");
        try (ManagedAggregator aggregator = factory.apply(ProviderSimulator.seeded(SEED))) {
            phase(name, aggregator, warmQueries);
            System.out.println(name + ": measurement...");
            Metrics m = phase(name, aggregator, testQueries);
            System.out.printf(Locale.ROOT, "%s finished: %.3f s, %.2f ops/sec%n", name, m.seconds(), m.throughput());
            return m;
        }
    }

    private static Metrics phase(String name, FlightHotelAggregator aggregator, List<SearchQuery> queries)
            throws Exception {
        long[] latencies = new long[queries.size()];
        CountDownLatch gate = new CountDownLatch(1);
        AtomicLong start = new AtomicLong();
        List<Future<?>> futures = new ArrayList<>(queries.size());
        // Identical lightweight client driver for every service; no nested use of its worker pool.
        try (var clients = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                for (int i = 0; i < queries.size(); i++) {
                    int index = i;
                    futures.add(clients.submit(() -> {
                        gate.await();
                        aggregator.aggregateOffers(queries.get(index));
                        latencies[index] = System.nanoTime() - start.get();
                        return null;
                    }));
                }
                THREADS.resetPeakThreadCount();
                start.set(System.nanoTime());
                gate.countDown();
                for (Future<?> future : futures) future.get();
                double seconds = (System.nanoTime() - start.get()) / 1e9;
                int peak = THREADS.getPeakThreadCount();
                Runtime runtime = Runtime.getRuntime();
                double heap = (runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0);
                Arrays.sort(latencies);
                return new Metrics(name, seconds, queries.size() / seconds, percentile(latencies, .50),
                        percentile(latencies, .95), percentile(latencies, .99), peak, heap);
            } finally {
                gate.countDown();
                for (Future<?> future : futures) if (!future.isDone()) future.cancel(true);
            }
        }
    }

    private static double percentile(long[] sorted, double p) {
        int index = Math.max(0, (int) Math.ceil(p * sorted.length) - 1);
        return sorted[index] / 1_000_000.0;
    }

    private static List<SearchQuery> queries(int count, int offset) {
        String[] airports = {"KBP", "LHR", "JFK", "CDG", "FRA", "AMS", "WAW", "MAD", "FCO", "VIE"};
        LocalDate today = LocalDate.now();
        List<SearchQuery> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            long n = (long) i + offset;
            int from = (int) (n % airports.length);
            int to = (from + 1 + (int) (n / airports.length % (airports.length - 1))) % airports.length;
            list.add(new SearchQuery(airports[from], airports[to], today.plusDays(1 + n / 90 % 365)));
        }
        return list;
    }
}
