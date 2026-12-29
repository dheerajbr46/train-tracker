package com.traintracker.simulation;

import com.traintracker.domain.Area;
import com.traintracker.domain.TrainType;
import com.traintracker.tracking.MapView;
import com.traintracker.tracking.PositionEstimator;
import com.traintracker.tracking.Quality;
import com.traintracker.tracking.TrackingService;
import com.traintracker.tracking.TrainPosition;
import com.traintracker.tracking.TrainStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs a whole simulated journey through the real estimator. */
class SimulatedJourneyTest {

    private final ManualClock clock = new ManualClock();
    private final TrackingService tracking =
            new TrackingService(new SimulatedTrainDataProvider(clock, 1), new PositionEstimator());

    @Test
    void showsEveryStateAndNeverJumpsFar() {
        Set<Quality> qualities = EnumSet.noneOf(Quality.class);
        Set<TrainStatus> statuses = EnumSet.noneOf(TrainStatus.class);
        double previousKm = -1;

        for (int second = 0; second < 8 * 3600; second += 10) {
            TrainPosition position = tracking.currentPosition("00001").orElseThrow();
            qualities.add(position.quality());
            statuses.add(position.status());
            assertTrue(position.delay().compareTo(Duration.ofMinutes(20)) < 0, "delay grew to " + position.delay());
            boolean newRun = position.km() == 0;
            if (previousKm >= 0 && !newRun) {
                double step = position.km() - previousKm;
                assertTrue(Math.abs(step) < 5, "jumped " + step + " km at second " + second);
            }
            previousKm = position.km();
            clock.advance(Duration.ofSeconds(10));
        }

        assertEquals(EnumSet.allOf(Quality.class), qualities);
        assertEquals(EnumSet.allOf(TrainStatus.class), statuses);
    }

    @Test
    void findsTrainsByNumberNameOrStation() {
        assertEquals(1, tracking.search("00001").size());
        assertTrue(tracking.search("rajdhani").stream().allMatch(train -> train.type() == TrainType.RAJDHANI));
        assertEquals("00001", tracking.search("warang").getFirst().number());
        assertEquals(0, tracking.search("zzz").size());
    }

    @Test
    void hasATrainOfEveryType() {
        var types = tracking.search("").stream().map(train -> train.type()).collect(java.util.stream.Collectors.toSet());
        assertEquals(TrainType.values().length - 1, types.size());
    }

    @Test
    void showsTrainsInTheVisibleAreaOnly() {
        MapView india = tracking.trainsIn(new Area(6, 68, 36, 98), Set.of());
        Area hyderabad = new Area(16.5, 77.5, 18.5, 79.5);
        MapView local = tracking.trainsIn(hyderabad, Set.of());

        assertTrue(india.total() > 60, "only " + india.total());
        assertTrue(local.total() > 0 && local.total() < india.total());
        assertTrue(local.trains().stream().allMatch(train -> hyderabad.contains(train.location())));
    }

    @Test
    void showsOnlyTheKindsAskedFor() {
        MapView view = tracking.trainsIn(new Area(6, 68, 36, 98), Set.of(TrainType.RAJDHANI));

        assertTrue(view.total() > 0);
        assertTrue(view.trains().stream().allMatch(train -> train.type() == TrainType.RAJDHANI));
    }

    @Test
    void replaysALittleMovementAtATimeUpToNow() {
        var provider = new SimulatedTrainDataProvider(clock, 1);
        var snapshots = provider.recentSnapshots();

        assertEquals(clock.instant(), snapshots.getLast().at());
        assertEquals(Duration.ofHours(24), Duration.between(snapshots.getFirst().at(), snapshots.getLast().at()));
        for (int i = 1; i < snapshots.size(); i++) {
            var before = snapshots.get(i - 1).trains().stream()
                    .collect(java.util.stream.Collectors.toMap(train -> train.number(), train -> train.location()));
            snapshots.get(i).trains().forEach(train -> {
                var was = before.get(train.number());
                // At the end of the line it can turn up elsewhere, because the next run is already on its way.
                boolean finished = was != null && was.distanceKmTo(
                        provider.findTrain(train.number()).orElseThrow().destination().location()) < 60;
                assertTrue(was == null || finished || was.distanceKmTo(train.location()) < 60,
                        "train " + train.number() + " jumped");
            });
        }
    }

    private static final class ManualClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T06:00:00Z");

        void advance(Duration by) {
            now = now.plus(by);
        }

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
