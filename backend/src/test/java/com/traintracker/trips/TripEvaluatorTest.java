package com.traintracker.trips;

import com.traintracker.domain.ActualTimes;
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
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TripEvaluatorTest {

    private static final Instant START = Instant.parse("2026-01-01T06:00:00Z");
    private static final GeoPoint ANYWHERE = new GeoPoint(17, 78);
    private static final Train TRAIN = new Train("1", "Test", TrainType.OTHER, List.of(
            stop("A", 0, 0, 0), stop("B", 60, 60, 65), stop("C", 120, 125, 130), stop("D", 180, 190, 190)),
            List.of(ANYWHERE));
    private static final Trip B_TO_C = new Trip(UUID.randomUUID(), "me", "DEMO", "1", "Test", TrainType.OTHER, START,
            new Trip.Place("B", "B"), new Trip.Place("C", "C"), 60, TripStage.UPCOMING,
            at(65), at(125), at(65), at(125), null, null,
            null, null, null);

    private final TripEvaluator evaluator = new TripEvaluator();

    @Test
    void saysWhenTheTrainReachesTheBoardingStation() {
        TripProgress progress = evaluate(new Observation(30, at(40)), 40); // 10 minutes late

        assertEquals(TripStage.ON_THE_WAY, progress.stage());
        assertEquals(at(70), progress.expectedAtBoarding());
        assertEquals(at(135), progress.expectedArrival());
        assertEquals("B", progress.nextStop());
        assertEquals(1, progress.stopsToGo());
    }

    @Test
    void switchesToTheDestinationOnceOnBoard() {
        TripProgress progress = evaluate(new Observation(90, at(95)), 95);

        assertEquals(TripStage.ON_BOARD, progress.stage());
        assertEquals("C", progress.nextStop());
        assertEquals(1, progress.stopsToGo());
    }

    @Test
    void doesNotClaimAnArrivalThatNobodyReported() {
        // Last seen at 95 minutes. By the timetable it reached C at 125, but there has been no word since.
        assertEquals(TripStage.ON_BOARD, evaluate(new Observation(90, at(95)), 140).stage());
        assertEquals(TripStage.COMPLETED, evaluate(new Observation(120, at(126)), 141).stage());
    }

    @Test
    void waitsBrieflyForTheExactArrivalTime() {
        assertEquals(TripStage.ON_BOARD, evaluate(new Observation(120, at(126)), 130).stage());

        Journey recorded = new Journey(TRAIN, START, new Observation(120, at(126)),
                Map.of("C", new ActualTimes(at(125), null)));
        TripProgress progress = evaluator.evaluate(B_TO_C, recorded, at(130));
        assertEquals(TripStage.COMPLETED, progress.stage());
        assertEquals(at(125), progress.actualArrival());
    }

    @Test
    void givesUpLongAfterTheTrainWentQuiet() {
        TripProgress progress = evaluate(new Observation(90, at(95)), 125 + 181);

        assertEquals(TripStage.COMPLETED, progress.stage());
        assertEquals(null, progress.actualArrival());
    }

    private TripProgress evaluate(Observation latest, int minute) {
        return evaluator.evaluate(B_TO_C, new Journey(TRAIN, START, latest), at(minute));
    }

    private static Instant at(int minute) {
        return START.plus(Duration.ofMinutes(minute));
    }

    private static Stop stop(String code, double km, int arrival, int departure) {
        return new Stop(code, code, ANYWHERE, km, Duration.ofMinutes(arrival), Duration.ofMinutes(departure), null);
    }
}
