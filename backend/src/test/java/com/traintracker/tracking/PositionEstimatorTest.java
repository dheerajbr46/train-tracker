package com.traintracker.tracking;

import com.traintracker.domain.GeoPoint;
import com.traintracker.domain.Journey;
import com.traintracker.domain.Observation;
import com.traintracker.domain.Stop;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PositionEstimatorTest {

    private static final Instant START = Instant.parse("2026-01-01T06:00:00Z");
    private static final GeoPoint ANYWHERE = new GeoPoint(17, 78);

    /** 60 km in 60 min, a 5 min halt, then another 60 km in 60 min. */
    private static final Train TRAIN = new Train("1", "Test", TrainType.OTHER, List.of(
            stop("A", 0, 0, 0), stop("B", 60, 60, 65), stop("C", 120, 125, 125)), List.of(ANYWHERE));

    private final PositionEstimator estimator = new PositionEstimator();

    @Test
    void followsTheTimetableWhenOnTime() {
        TrainPosition position = at(40, seen(30, 30));

        assertEquals(40, position.km(), 0.01);
        assertEquals(60, position.speedKmph(), 0.01);
        assertEquals(TrainStatus.RUNNING, position.status());
        assertEquals(Duration.ZERO, position.delay());
        assertEquals(1, position.nextStopIndex());
    }

    @Test
    void carriesTheDelayForwardToLaterStops() {
        TrainPosition position = at(50, seen(30, 40));

        assertEquals(Duration.ofMinutes(10), position.delay());
        assertEquals(40, position.km(), 0.01);
        assertEquals(START.plus(Duration.ofMinutes(135)), position.stops().getLast().expectedArrival());
    }

    @Test
    void waitingWithinTheScheduledHaltIsNotADelay() {
        TrainPosition position = at(63, seen(60, 63));

        assertEquals(Duration.ZERO, position.delay());
        assertEquals(TrainStatus.AT_STATION, position.status());
        assertEquals(0, position.speedKmph(), 0.01);
        assertEquals(2, position.nextStopIndex());
    }

    @Test
    void overstayingAHaltIsADelay() {
        assertEquals(Duration.ofMinutes(7), at(72, seen(60, 72)).delay());
    }

    @Test
    void staysAtItsFirstStationUntilSomebodySeesItLeave() {
        TrainPosition held = at(50, seen(0, 40));
        assertEquals(TrainStatus.NOT_STARTED, held.status());
        assertEquals(0, held.km(), 0.01);
        assertTrue(held.delay().toMinutes() >= 50, "only " + held.delay());
    }

    @Test
    void saysHowMuchToTrustThePosition() {
        assertEquals(Quality.LIVE, at(35, seen(30, 30)).quality());
        assertEquals(Quality.ESTIMATED, at(36, seen(30, 30)).quality());
        assertEquals(Quality.ESTIMATED, at(50, seen(30, 30)).quality());
        assertEquals(Quality.STALE, at(51, seen(30, 30)).quality());
        assertEquals(Quality.STALE, at(51, null).quality());
    }

    @Test
    void waitsAtTheOriginBeforeDeparture() {
        TrainPosition position = at(-5, seen(0, -6));

        assertEquals(TrainStatus.NOT_STARTED, position.status());
        assertEquals(Duration.ZERO, position.delay());
        assertEquals(0, position.km(), 0.01);
    }

    @Test
    void stopsAtTheDestination() {
        TrainPosition position = at(300, seen(120, 130));

        assertEquals(TrainStatus.ARRIVED, position.status());
        assertEquals(120, position.km(), 0.01);
        assertEquals(Duration.ofMinutes(5), position.delay());
        assertEquals(Quality.LIVE, position.quality());
    }

    private TrainPosition at(int minute, Observation observation) {
        return estimator.estimate(new Journey(TRAIN, START, observation), START.plus(Duration.ofMinutes(minute)));
    }

    private static Observation seen(double km, int minute) {
        return new Observation(km, START.plus(Duration.ofMinutes(minute)));
    }

    private static Stop stop(String code, double km, int arrival, int departure) {
        return new Stop(code, code, ANYWHERE, km, Duration.ofMinutes(arrival), Duration.ofMinutes(departure), null);
    }
}
