package com.traintracker.trips;

import com.traintracker.domain.TrainType;
import com.traintracker.tracking.Quality;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class TripRepositoryTest {

    private static final Instant START = Instant.parse("2026-01-01T06:00:00Z");
    /** Not a real source, so the background updates leave these trips alone. */
    private static final String SOURCE = "TEST";

    @Autowired
    private TripRepository repository;

    private final String owner = UUID.randomUUID().toString();

    @Test
    void savesTripsAndReadsThemBackUnchanged() {
        Trip later = trip(5);
        Trip sooner = trip(1);
        repository.insert(later);
        repository.insert(sooner);

        assertEquals(List.of(sooner, later), repository.findByOwner(owner, SOURCE));
        assertEquals(List.of(), repository.findByOwner(owner, "DEMO"));
    }

    @Test
    void savesProgressAndStopsFollowingCompletedTrips() {
        Trip trip = trip(1);
        repository.insert(trip);
        Trip completed = trip.with(new TripProgress(TripStage.COMPLETED, Quality.LIVE, Duration.ofMinutes(9),
                START, START.plusSeconds(60), START.plusSeconds(120), START.plusSeconds(61), START.plusSeconds(121),
                null, null, null, 0));
        repository.updateProgress(completed);

        assertEquals(List.of(completed), repository.findByOwner(owner, SOURCE));
        assertFalse(repository.findUnfinished(SOURCE).contains(completed));
    }

    @Test
    void deletesOnlyTheOwnersTrips() {
        Trip trip = trip(1);
        repository.insert(trip);

        assertFalse(repository.delete(trip.id(), "somebody else"));
        assertTrue(repository.delete(trip.id(), owner));
        assertEquals(List.of(), repository.findByOwner(owner, SOURCE));
    }

    private Trip trip(int day) {
        Instant departure = START.plus(Duration.ofDays(day));
        Instant arrival = departure.plus(Duration.ofHours(2));
        return new Trip(UUID.randomUUID(), owner, SOURCE, "12001", "Test Express", TrainType.EXPRESS, departure,
                new Trip.Place("A", "Alpha"), new Trip.Place("B", "Beta"), 120.5, TripStage.UPCOMING,
                departure, arrival, departure, arrival, null, null);
    }
}
