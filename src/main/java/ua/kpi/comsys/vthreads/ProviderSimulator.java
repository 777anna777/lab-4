package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;

final class ProviderSimulator {
    static final List<String> NAMES = List.of("SkyScanner", "Booking", "Expedia");
    record Plan(int delayMs, boolean timeout, List<TravelOffer> offers) {}
    static final class ProviderTimeout extends RuntimeException {
        ProviderTimeout() { super("Provider timeout"); }
    }
    private final BiFunction<String, SearchQuery, Plan> planner;

    ProviderSimulator() { this((name, q) -> randomPlan(name, q, ThreadLocalRandom.current())); }
    ProviderSimulator(BiFunction<String, SearchQuery, Plan> planner) { this.planner = planner; }

    // Repeated benchmark inputs produce identical workloads for all three implementations.
    static ProviderSimulator seeded(long seed) {
        return new ProviderSimulator((name, q) -> randomPlan(name, q,
                new Random(seed ^ ((long) q.hashCode() << 32) ^ name.hashCode())));
    }

    Plan plan(String name, SearchQuery q) { return planner.apply(name, q); }

    private static Plan randomPlan(String name, SearchQuery q, Random random) {
        int delay = random.nextInt(200, 801);
        boolean timeout = random.nextDouble() < 0.15;
        List<TravelOffer> offers = new ArrayList<>();
        int count = random.nextInt(1, 4);
        if (!timeout) {
            for (int i = 0; i < count; i++) {
                BigDecimal price = BigDecimal.valueOf(random.nextInt(5000, 250001), 2);
                double rating = random.nextInt(10, 51) / 10.0;
                offers.add(new TravelOffer(name, price, rating,
                        q.origin() + " -> " + q.destination() + " | " + q.date() + " | offer " + (i + 1)));
            }
        }
        return new Plan(delay, timeout, List.copyOf(offers));
    }

    List<TravelOffer> blocking(String name, SearchQuery q) throws InterruptedException {
        Plan plan = plan(name, q);
        Thread.sleep(plan.delayMs());
        return complete(plan);
    }

    List<TravelOffer> complete(Plan plan) {
        if (plan.timeout()) throw new ProviderTimeout();
        return plan.offers();
    }
}
