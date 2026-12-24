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

class RefreshPolicyTest {

    private static final Instant START = Instant.parse("2026-01-01T06:00:00Z");
    private static final GeoPoint ANYWHERE = new GeoPoint(17, 78);

    /** A long first leg, then a short hop. */
    private static final Train TRAIN = new Train("1", "Test", TrainType.OTHER, List.of(
            stop("A", 0, 0, 0), stop("B", 120, 120, 125), stop("C", 130, 135, 135)), List.of(ANYWHERE));

    private final RefreshPolicy policy =
            new RefreshPolicy(Duration.ofMinutes(2), Duration.ofMinutes(5), Duration.ofMinutes(10));

    @Test
    void asksMoreOftenAsTheStationGetsCloser() {
        assertEquals(10, minutesAt(60, 60));
        assertEquals(5, minutesAt(95, 95));
        assertEquals(2, minutesAt(112, 112));
    }

    @Test
    void countsTheDelay() {
        // Due in 8 minutes by the timetable, but running 40 minutes late.
        assertEquals(10, minutesAt(72, 112));
    }

    @Test
    void doesNotAskConstantlyOnShortHops() {
        assertEquals(5, minutesAt(125, 130));
    }

    @Test
    void almostStopsAfterArrival() {
        assertEquals(180, minutesAt(130, 140));
    }

    @Test
    void usesTheNormalPaceWithoutAReport() {
        assertEquals(Duration.ofMinutes(5), policy.nextRefresh(new Journey(TRAIN, START, null), START));
    }

    private long minutesAt(double km, int minute) {
        Instant now = START.plus(Duration.ofMinutes(minute));
        return policy.nextRefresh(new Journey(TRAIN, START, new Observation(km, now)), now).toMinutes();
    }

    private static Stop stop(String code, double km, int arrival, int departure) {
        return new Stop(code, code, ANYWHERE, km, Duration.ofMinutes(arrival), Duration.ofMinutes(departure), null);
    }
}
