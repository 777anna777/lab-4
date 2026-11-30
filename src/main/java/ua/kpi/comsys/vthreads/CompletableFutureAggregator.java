package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class CompletableFutureAggregator implements ManagedAggregator {
    private final ProviderSimulator simulator;
    private final ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(10);
    private final boolean asyncTimer;
    public CompletableFutureAggregator() { this(new ProviderSimulator(), false); }
    CompletableFutureAggregator(ProviderSimulator simulator) { this(simulator, false); }
    CompletableFutureAggregator(ProviderSimulator simulator, boolean asyncTimer) {
        this.simulator = simulator;
        this.asyncTimer = asyncTimer;
    }

    private CompletableFuture<List<TravelOffer>> request(String name, SearchQuery query) {
        CompletableFuture<List<TravelOffer>> pending;
        if (asyncTimer) {
            // Optional genuinely nonblocking transport: a timer models I/O completion.
            ProviderSimulator.Plan plan = simulator.plan(name, query);
            pending = new CompletableFuture<>();
            var promise = pending;
            scheduler.schedule(() -> {
                try { promise.complete(simulator.complete(plan)); }
                catch (Throwable e) { promise.completeExceptionally(e); }
            }, plan.delayMs(), TimeUnit.MILLISECONDS);
        } else {
            // Strict specification: blocking I/O on a dedicated bounded executor,
            // with nonblocking CompletableFuture composition.
            pending = CompletableFuture.supplyAsync(() -> {
                try { return simulator.blocking(name, query); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new CompletionException(e);
                }
            }, scheduler);
        }
        return pending.exceptionally(error -> {
            Throwable cause = error instanceof CompletionException ? error.getCause() : error;
            if (cause instanceof ProviderSimulator.ProviderTimeout) return List.of();
            throw AggregationSupport.propagate(cause);
        });
    }

    public CompletableFuture<AggregatedResult> aggregateOffersAsync(SearchQuery query) {
        long start = System.nanoTime();
        AggregationSupport.validate(query);
        List<CompletableFuture<List<TravelOffer>>> tasks = ProviderSimulator.NAMES.stream()
                .map(name -> request(name, query)).toList();
        return CompletableFuture.allOf(tasks.toArray(CompletableFuture<?>[]::new))
                .thenApply(ignored -> {
                    List<TravelOffer> offers = new ArrayList<>();
                    for (var task : tasks) offers.addAll(task.join()); // all already completed
                    return AggregationSupport.result(query, offers, start);
                });
    }

    @Override public AggregatedResult aggregateOffers(SearchQuery query) {
        return aggregateOffersAsync(query).join(); // required synchronous interface
    }
    @Override public void close() { scheduler.close(); }
}
