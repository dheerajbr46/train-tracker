package com.traintracker.trips;

import com.traintracker.domain.Disruption;
import com.traintracker.simulation.SimulatedTrainDataProvider;
import com.traintracker.start.LateStartService;
import com.traintracker.trips.TripService.Departure;
import com.traintracker.trips.TripService.TrackedTrip;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Follows trips on simulated trains, from saving them to history. */
class TripServiceTest {

    private static final String ME = "me";
    private static final String TRAIN = "00001"; // Secunderabad to Vijayawada

    private final ManualClock clock = new ManualClock();
    private final TripService trips =
            service(new SimulatedTrainDataProvider(clock, 1));

    @Test
    void goesThroughEveryStageAndEndsInHistoryWithRealTimes() {
        Departure run = trips.departures(TRAIN, "WL").get(1);
        trips.add(ME, TRAIN, run.runStart(), "WL", "KMT");

        List<TripStage> stages = new ArrayList<>();
        for (int minute = 0; minute < 24 * 60; minute++) {
            trips.updateAll(); // Nobody has the app open.
            TripStage stage = only().trip().stage();
            if (stages.isEmpty() || stages.getLast() != stage) {
                stages.add(stage);
            }
            clock.now = clock.now.plus(Duration.ofMinutes(1));
        }

        assertEquals(List.of(TripStage.UPCOMING, TripStage.ON_THE_WAY, TripStage.BOARDING, TripStage.ON_BOARD,
                TripStage.COMPLETED), stages);
        Trip trip = only().trip();
        Duration lateLeaving = Duration.between(trip.scheduledDeparture(), trip.actualDeparture());
        Duration lateArriving = Duration.between(trip.scheduledArrival(), trip.actualArrival());
        assertTrue(lateLeaving.toMinutes() > 0 && lateLeaving.toMinutes() < 20, "left " + lateLeaving);
        assertTrue(lateArriving.toMinutes() > 0 && lateArriving.toMinutes() < 20, "arrived " + lateArriving);
    }

    @Test
    void doesNotFollowATrainDaysAhead() {
        Departure run = trips.departures(TRAIN, "WL").getLast();
        trips.add(ME, TRAIN, run.runStart(), "WL", "KMT");

        assertEquals(null, only().progress());
        assertEquals(TripStage.UPCOMING, only().trip().stage());
    }

    @Test
    void offersDeparturesFromTheChosenStation() {
        List<Departure> departures = trips.departures(TRAIN, "WL");

        assertTrue(departures.size() > 10, "only " + departures.size());
        assertTrue(departures.stream().allMatch(run -> run.scheduledDeparture().isAfter(run.runStart())), "offset");
        assertTrue(!departures.getFirst().scheduledDeparture().isBefore(clock.now.minus(Duration.ofHours(3))), "too old");
    }

    @Test
    void acceptsARunThatWentToTheBrowserAndBack() {
        Instant run = trips.departures(TRAIN, "WL").getFirst().runStart();
        trips.add(ME, TRAIN, Instant.ofEpochMilli(run.toEpochMilli()), "WL", "KMT");
        assertEquals(1, trips.trips(ME).size());
    }

    @Test
    void refusesTripsThatMakeNoSense() {
        Instant run = trips.departures(TRAIN, "WL").getFirst().runStart();
        assertThrows(InvalidTripException.class, () -> trips.add(ME, TRAIN, run, "KMT", "WL"));
        assertThrows(InvalidTripException.class, () -> trips.add(ME, TRAIN, run, "WL", "WL"));
        assertThrows(InvalidTripException.class, () -> trips.add(ME, TRAIN, run, "WL", "NDLS"));
        assertThrows(InvalidTripException.class, () -> trips.add(ME, TRAIN, run.plusSeconds(60), "WL", "KMT"));
        assertThrows(InvalidTripException.class, () -> trips.add(ME, "99999", run, "WL", "KMT"));

        trips.add(ME, TRAIN, run, "WL", "KMT");
        assertThrows(InvalidTripException.class, () -> trips.add(ME, TRAIN, run, "WL", "BZA"));
    }

    @Test
    void keepsPeoplesTripsApart() {
        Instant run = trips.departures(TRAIN, "WL").getFirst().runStart();
        Trip mine = trips.add(ME, TRAIN, run, "WL", "KMT");

        assertEquals(0, trips.trips("somebody else").size());
        assertTrue(!trips.remove("somebody else", mine.id()), "deleted another person's trip");
        assertTrue(trips.remove(ME, mine.id()), "could not delete own trip");
        assertEquals(0, trips.trips(ME).size());
    }

    @Test
    void recordsACancelledTrainAsCancelled() {
        SimulatedTrainDataProvider provider = new SimulatedTrainDataProvider(clock, 1);
        Disruption cancelled = provider.disruptions(Duration.ZERO).stream()
                .filter(change -> change.kind() == Disruption.Kind.CANCELLED)
                .findFirst().orElseThrow();
        String from = provider.findTrain(cancelled.number()).orElseThrow().origin().code();
        String to = provider.findTrain(cancelled.number()).orElseThrow().destination().code();
        Instant run = trips.departures(cancelled.number(), from).stream().map(Departure::runStart)
                .filter(start -> start.atZone(ZoneId.of("Asia/Kolkata")).toLocalDate().equals(cancelled.startDate()))
                .findFirst().orElseThrow();
        trips.add(ME, cancelled.number(), run, from, to);

        clock.now = run.minus(Duration.ofHours(5));
        assertEquals(Disruption.Kind.CANCELLED, only().disruption().kind());
        assertEquals(null, only().progress());
        clock.now = run.plusSeconds(60);
        assertEquals(TripStage.CANCELLED, only().trip().stage());
        assertEquals(List.of(), trips.updateAll());
    }

    @Test
    void sharesATripOnlyWhileItsOwnerWantsTo() {
        Instant run = trips.departures(TRAIN, "WL").getFirst().runStart();
        Trip trip = trips.add(ME, TRAIN, run, "WL", "KMT");

        assertTrue(!trips.share("somebody else", trip.id(), "link"), "shared another person's trip");
        assertTrue(trips.shared("link").isEmpty(), "visible before sharing");
        trips.share(ME, trip.id(), "link");
        assertEquals(trip.id(), trips.shared("link").orElseThrow().trip().id());
        trips.share(ME, trip.id(), null);
        assertTrue(trips.shared("link").isEmpty(), "visible after sharing stopped");
    }

    private static TripService service(SimulatedTrainDataProvider provider) {
        return new TripService(provider, new InMemoryTripRepository(), new LateStartService(provider));
    }

    private TrackedTrip only() {
        List<TrackedTrip> all = trips.trips(ME);
        assertEquals(1, all.size());
        return all.getFirst();
    }

    private static final class ManualClock extends Clock {
        Instant now = Instant.parse("2026-01-01T06:00:00.123456789Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
