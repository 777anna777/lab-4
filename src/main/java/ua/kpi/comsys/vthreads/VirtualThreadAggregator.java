package ua.kpi.comsys.vthreads;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class VirtualThreadAggregator implements ManagedAggregator {
    private final ProviderSimulator simulator;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    public VirtualThreadAggregator() { this(new ProviderSimulator()); }
    VirtualThreadAggregator(ProviderSimulator simulator) { this.simulator = simulator; }
    @Override public AggregatedResult aggregateOffers(SearchQuery query) {
        return BlockingAggregation.run(query, simulator, executor);
    }
    @Override public void close() { executor.close(); }
}
