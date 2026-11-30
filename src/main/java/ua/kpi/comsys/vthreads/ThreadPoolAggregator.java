package ua.kpi.comsys.vthreads;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class ThreadPoolAggregator implements ManagedAggregator {
    private final ProviderSimulator simulator;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(10, 10, 0L,
            TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>());
    public ThreadPoolAggregator() { this(new ProviderSimulator()); }
    ThreadPoolAggregator(ProviderSimulator simulator) { this.simulator = simulator; }
    @Override public AggregatedResult aggregateOffers(SearchQuery query) {
        return BlockingAggregation.run(query, simulator, executor);
    }
    @Override public void close() { executor.close(); }
}
