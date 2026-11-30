package ua.kpi.comsys.vthreads;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import static org.junit.jupiter.api.Assertions.*;

class AggregatorTest {
    private static final List<Function<ProviderSimulator, ManagedAggregator>> MODELS = List.of(
            ThreadPoolAggregator::new, CompletableFutureAggregator::new, VirtualThreadAggregator::new,
            simulator -> new CompletableFutureAggregator(simulator, true));
    private static final SearchQuery VALID = new SearchQuery("KBP", "LHR", LocalDate.now().plusDays(1));

    private static ProviderSimulator mock(boolean allFail) {
        return new ProviderSimulator((name, q) -> new ProviderSimulator.Plan(5,
                allFail || name.equals("Booking"), List.of(new TravelOffer(name,
                new BigDecimal("120.00"), 4.5, "test offer"))));
    }

    @Test void validatesAllModels() {
        LocalDate today = LocalDate.now();
        var invalid = Arrays.asList(null, new SearchQuery(null, "LHR", today.plusDays(1)),
                new SearchQuery("kbp", "LHR", today.plusDays(1)),
                new SearchQuery("KB12", "LHR", today.plusDays(1)),
                new SearchQuery("KBP", null, today.plusDays(1)),
                new SearchQuery("KBP", "lhR", today.plusDays(1)),
                new SearchQuery("KBP", "KBP", today.plusDays(1)),
                new SearchQuery("KBP", "LHR", null),
                new SearchQuery("KBP", "LHR", today),
                new SearchQuery("KBP", "LHR", today.minusDays(1)),
                new SearchQuery("KBP", "LHR", today.plusYears(1).plusDays(1)));
        for (var factory : MODELS) try (var aggregator = factory.apply(mock(false))) {
            for (SearchQuery q : invalid) assertThrows(IllegalArgumentException.class,
                    () -> aggregator.aggregateOffers(q));
            assertDoesNotThrow(() -> aggregator.aggregateOffers(new SearchQuery("KBP", "LHR", today.plusYears(1))));
        }
    }

    @Test void mergesSuccessAndIgnoresTimeout() {
        for (var factory : MODELS) try (var aggregator = factory.apply(mock(false))) {
            var result = aggregator.aggregateOffers(VALID);
            assertEquals(VALID, result.query());
            assertTrue(result.traceId().startsWith("TRACE-FLIGHT-"));
            assertDoesNotThrow(() -> UUID.fromString(result.traceId().substring("TRACE-FLIGHT-".length())));
            assertNotEquals(result.traceId(), aggregator.aggregateOffers(VALID).traceId());
            assertTrue(result.executionTimeMs() >= 0);
            assertEquals(List.of("SkyScanner", "Expedia"), result.offers().stream().map(TravelOffer::providerName).toList());
        }
    }

    @Test void allTimeoutsYieldEmptyResult() {
        for (var factory : MODELS) try (var aggregator = factory.apply(mock(true))) {
            assertTrue(aggregator.aggregateOffers(VALID).offers().isEmpty());
        }
    }

    @Test void randomPlansMeetRanges() {
        var simulator = new ProviderSimulator();
        for (int i = 0; i < 1000; i++) {
            var plan = simulator.plan("Booking", VALID);
            assertTrue(plan.delayMs() >= 200 && plan.delayMs() <= 800);
            for (var offer : plan.offers()) {
                assertTrue(offer.price().compareTo(new BigDecimal("50.00")) >= 0);
                assertTrue(offer.price().compareTo(new BigDecimal("2500.00")) <= 0);
                assertTrue(offer.rating() >= 1.0 && offer.rating() <= 5.0);
            }
        }
    }

    @Test void asyncApiCompletes() {
        try (var aggregator = new CompletableFutureAggregator(mock(false))) {
            assertEquals(2, aggregator.aggregateOffersAsync(VALID).join().offers().size());
        }
    }
}
