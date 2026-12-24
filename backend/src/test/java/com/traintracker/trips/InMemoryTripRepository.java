package com.traintracker.trips;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Keeps trips in a map, so trip rules can be tested without a database. */
public class InMemoryTripRepository implements TripRepository {

    private final Map<UUID, Trip> trips = new LinkedHashMap<>();

    @Override
    public synchronized void insert(Trip trip) {
        trips.put(trip.id(), trip);
    }

    @Override
    public synchronized void updateProgress(Trip trip) {
        trips.replace(trip.id(), trip);
    }

    @Override
    public synchronized List<Trip> findByOwner(String ownerHash, String source) {
        return trips.values().stream()
                .filter(trip -> trip.ownerHash().equals(ownerHash) && trip.source().equals(source))
                .sorted(Comparator.comparing(Trip::scheduledDeparture))
                .toList();
    }

    @Override
    public synchronized List<Trip> findUnfinished(String source) {
        return trips.values().stream()
                .filter(trip -> trip.source().equals(source) && trip.stage() != TripStage.COMPLETED)
                .toList();
    }

    @Override
    public synchronized boolean delete(UUID id, String ownerHash) {
        return trips.values().removeIf(trip -> trip.id().equals(id) && trip.ownerHash().equals(ownerHash));
    }
}
