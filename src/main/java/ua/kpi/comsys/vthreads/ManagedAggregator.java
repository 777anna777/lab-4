package ua.kpi.comsys.vthreads;

interface ManagedAggregator extends FlightHotelAggregator, AutoCloseable {
    @Override void close();
}
