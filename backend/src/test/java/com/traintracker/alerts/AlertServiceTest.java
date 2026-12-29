package com.traintracker.alerts;

import com.traintracker.alerts.Alert.Kind;
import com.traintracker.domain.Disruption;
import com.traintracker.simulation.SimulatedTrainDataProvider;
import com.traintracker.start.LateStartService;
import com.traintracker.trips.InMemoryTripRepository;
import com.traintracker.trips.TripService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Follows whole trips and looks at what the traveller was told. */
class AlertServiceTest {

    private static final String ME = "me";

    private final ManualClock clock = new ManualClock();
    private final SimulatedTrainDataProvider provider = new SimulatedTrainDataProvider(clock, 1);
    private final TripService trips = new TripService(provider, new InMemoryTripRepository(), new LateStartService(provider));
    private final List<Alert> sent = new ArrayList<>();
    private final AlertService alerts = new AlertService(trips, new InMemoryAlerts(), (owner, alert) -> sent.add(alert));

    @Test
    void tellsOnlyWhatMattersOnAnOrdinaryTrip() {
        travel("00001", "WL", "KMT", 1);
        assertEquals(List.of(Kind.LEAVE_NOW, Kind.BOARD_SOON, Kind.GET_OFF_SOON), kinds());
    }

    @Test
    void warnsOfALateStartThenOfTheRefund() {
        String from = provider.findTrain("00106").orElseThrow().origin().code();
        String to = provider.findTrain("00106").orElseThrow().destination().code();
        travel("00106", from, to, 1);

        assertEquals(Kind.LATE_START, sent.getFirst().kind());
        assertTrue(kinds().contains(Kind.REFUND), "no refund in " + kinds());
        assertTrue(kinds().indexOf(Kind.REFUND) < kinds().indexOf(Kind.GET_OFF_SOON), kinds().toString());
        assertEquals(sent.size(), sent.stream().map(Alert::key).distinct().count());
        assertTrue(sent.size() <= 9, "too many: " + sent.stream().map(Alert::title).toList());
    }

    @Test
    void saysNothingMoreAboutACancelledTrain() {
        Disruption cancelled = provider.disruptions(Duration.ZERO).stream()
                .filter(change -> change.kind() == Disruption.Kind.CANCELLED).findFirst().orElseThrow();
        var train = provider.findTrain(cancelled.number()).orElseThrow();
        List<TripService.Departure> runs = trips.departures(cancelled.number(), train.origin().code());
        int index = 0;
        while (!runs.get(index).runStart().atZone(ZoneId.of("Asia/Kolkata")).toLocalDate().equals(cancelled.startDate())) {
            index++;
        }
        travel(cancelled.number(), train.origin().code(), train.destination().code(), index);
        assertEquals(List.of(Kind.CANCELLED), kinds());
    }

    @Test
    void remindsOnlyThoseWhoWantIt() {
        Instant run = trips.departures("00001", "WL").get(1).runStart();
        UUID id = trips.add(ME, "00001", run, "WL", "KMT").id();
        trips.remindBefore(ME, id, null);
        follow();
        assertTrue(!kinds().contains(Kind.LEAVE_NOW), kinds().toString());
    }

    private void travel(String train, String from, String to, int departure) {
        trips.add(ME, train, trips.departures(train, from).get(departure).runStart(), from, to);
        follow();
    }

    private void follow() {
        for (int i = 0; i < 6 * 24 * 60 / 2 && !trips.trips(ME).getFirst().trip().stage().isFinished(); i++) {
            alerts.update();
            clock.now = clock.now.plus(Duration.ofMinutes(2));
        }
        assertTrue(trips.trips(ME).getFirst().trip().stage().isFinished(), "never finished");
    }

    private List<Kind> kinds() {
        return sent.stream().map(Alert::kind).toList();
    }

    private static final class InMemoryAlerts implements AlertRepository {
        private final List<Alert> alerts = new ArrayList<>();

        @Override
        public void insert(Alert alert) {
            alerts.add(alert);
        }

        @Override
        public List<Alert> findByTrip(UUID tripId) {
            return alerts.stream().filter(alert -> alert.tripId().equals(tripId)).toList();
        }
    }

    private static final class ManualClock extends Clock {
        Instant now = Instant.parse("2026-01-01T06:00:00Z");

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
