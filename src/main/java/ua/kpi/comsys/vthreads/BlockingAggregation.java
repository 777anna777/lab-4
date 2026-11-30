package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

final class BlockingAggregation {
    private BlockingAggregation() {}
    static AggregatedResult run(SearchQuery query, ProviderSimulator simulator, ExecutorService executor) {
        long start = System.nanoTime();
        AggregationSupport.validate(query);
        List<Future<List<TravelOffer>>> tasks = new ArrayList<>();
        try {
            for (String name : ProviderSimulator.NAMES)
                tasks.add(executor.submit(() -> simulator.blocking(name, query)));
            List<TravelOffer> offers = new ArrayList<>();
            for (Future<List<TravelOffer>> task : tasks) {
                try { offers.addAll(task.get()); }
                catch (ExecutionException e) {
                    if (!(e.getCause() instanceof ProviderSimulator.ProviderTimeout))
                        throw AggregationSupport.propagate(e.getCause());
                }
            }
            return AggregationSupport.result(query, offers, start);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Aggregation interrupted", e);
        } finally {
            for (Future<?> task : tasks) if (!task.isDone()) task.cancel(true);
        }
    }
}
