package com.traintracker.trips;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
                .filter(trip -> trip.source().equals(source) && !trip.stage().isFinished())
                .toList();
    }

    @Override
    public synchronized boolean delete(UUID id, String ownerHash) {
        return trips.values().removeIf(trip -> trip.id().equals(id) && trip.ownerHash().equals(ownerHash));
    }

    @Override
    public synchronized void updateAnnouncedPlatform(UUID id, String platform) {
        trips.computeIfPresent(id, (key, t) -> with(t, platform, t.leaveMinutes(), t.shareHash()));
    }

    @Override
    public synchronized boolean updateLeaveMinutes(UUID id, String ownerHash, Integer minutes) {
        return owns(id, ownerHash)
                && trips.computeIfPresent(id, (key, t) -> with(t, t.announcedPlatform(), minutes, t.shareHash())) != null;
    }

    @Override
    public synchronized boolean updateShare(UUID id, String ownerHash, String shareHash) {
        return owns(id, ownerHash)
                && trips.computeIfPresent(id, (key, t) -> with(t, t.announcedPlatform(), t.leaveMinutes(), shareHash)) != null;
    }

    @Override
    public synchronized Optional<Trip> findByShare(String shareHash, String source) {
        return trips.values().stream()
                .filter(trip -> shareHash.equals(trip.shareHash()) && trip.source().equals(source)).findFirst();
    }

    private boolean owns(UUID id, String ownerHash) {
        return trips.containsKey(id) && trips.get(id).ownerHash().equals(ownerHash);
    }

    private static Trip with(Trip t, String platform, Integer leaveMinutes, String shareHash) {
        return new Trip(t.id(), t.ownerHash(), t.source(), t.trainNumber(), t.trainName(), t.trainType(), t.runStart(),
                t.boarding(), t.destination(), t.distanceKm(), t.stage(), t.scheduledDeparture(), t.scheduledArrival(),
                t.expectedDeparture(), t.expectedArrival(), t.actualDeparture(), t.actualArrival(),
                platform, leaveMinutes, shareHash);
    }
}
