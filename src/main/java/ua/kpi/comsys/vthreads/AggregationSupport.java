package ua.kpi.comsys.vthreads;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

final class AggregationSupport {
    private static final Pattern IATA = Pattern.compile("[A-Z]{3}");
    private AggregationSupport() {}

    static void validate(SearchQuery q) {
        if (q == null) throw new IllegalArgumentException("query is required");
        if (q.origin() == null || !IATA.matcher(q.origin()).matches())
            throw new IllegalArgumentException("origin must be a 3-letter uppercase IATA code");
        if (q.destination() == null || !IATA.matcher(q.destination()).matches()
                || q.origin().equals(q.destination()))
            throw new IllegalArgumentException("destination must be a different uppercase IATA code");
        LocalDate today = LocalDate.now();
        if (q.date() == null || !q.date().isAfter(today) || q.date().isAfter(today.plusYears(1)))
            throw new IllegalArgumentException("date must be in the future, within one year");
    }

    static AggregatedResult result(SearchQuery q, List<TravelOffer> offers, long start) {
        String trace = "TRACE-FLIGHT-" + UUID.randomUUID();
        return new AggregatedResult(trace, q, List.copyOf(offers),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
    }

    static RuntimeException propagate(Throwable cause) {
        if (cause instanceof RuntimeException e) return e;
        if (cause instanceof Error e) throw e;
        return new IllegalStateException(cause);
    }
}
