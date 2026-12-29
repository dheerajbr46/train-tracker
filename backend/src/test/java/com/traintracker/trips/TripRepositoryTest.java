package com.traintracker.trips;

import com.traintracker.alerts.Alert;
import com.traintracker.alerts.AlertRepository;
import com.traintracker.domain.TrainType;
import com.traintracker.push.PushRepository;
import com.traintracker.push.PushSubscription;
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
    @Autowired
    private AlertRepository alerts;
    @Autowired
    private PushRepository push;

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

    @Test
    void savesRemindersAndSharingForTheOwnerOnly() {
        Trip trip = trip(1);
        repository.insert(trip);

        assertFalse(repository.updateLeaveMinutes(trip.id(), "somebody else", 30));
        assertTrue(repository.updateLeaveMinutes(trip.id(), owner, null));
        String link = UUID.randomUUID().toString();
        assertFalse(repository.updateShare(trip.id(), "somebody else", link));
        assertTrue(repository.updateShare(trip.id(), owner, link));
        repository.updateAnnouncedPlatform(trip.id(), "4");

        Trip found = repository.findByShare(link, SOURCE).orElseThrow();
        assertEquals(null, found.leaveMinutes());
        assertEquals("4", found.announcedPlatform());
        assertTrue(repository.updateShare(trip.id(), owner, null));
        assertTrue(repository.findByShare(link, SOURCE).isEmpty());
    }

    @Test
    void keepsAlertsWithTheirTripAndRemovesThemWithIt() {
        Trip trip = trip(1);
        repository.insert(trip);
        Alert first = new Alert(trip.id(), "late-30", Alert.Kind.LATE, "Late", "By \"30\" min", START);
        Alert second = new Alert(trip.id(), "late-60", Alert.Kind.LATE, "Late", "By 60 min", START.plusSeconds(60));
        alerts.insert(first);
        alerts.insert(second);

        assertEquals(List.of(second, first), alerts.findByTrip(trip.id()));
        repository.delete(trip.id(), owner);
        assertEquals(List.of(), alerts.findByTrip(trip.id()));
    }

    @Test
    void movesABrowsersSubscriptionToItsLatestOwner() {
        String endpoint = "https://fcm.googleapis.com/" + UUID.randomUUID();
        PushSubscription subscription = new PushSubscription(endpoint, "key", "auth");
        push.save("before", subscription);
        push.save(owner, subscription);

        assertEquals(List.of(subscription), push.findByOwner(owner));
        assertFalse(push.findByOwner("before").contains(subscription));
        push.delete(endpoint);
        assertEquals(List.of(), push.findByOwner(owner));
    }

    private Trip trip(int day) {
        Instant departure = START.plus(Duration.ofDays(day));
        Instant arrival = departure.plus(Duration.ofHours(2));
        return new Trip(UUID.randomUUID(), owner, SOURCE, "12001", "Test Express", TrainType.EXPRESS, departure,
                new Trip.Place("A", "Alpha"), new Trip.Place("B", "Beta"), 120.5, TripStage.UPCOMING,
                departure, arrival, departure, arrival, null, null,
                null, 60, null);
    }
}
