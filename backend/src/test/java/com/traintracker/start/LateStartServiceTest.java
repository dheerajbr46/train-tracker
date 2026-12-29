package com.traintracker.start;

import com.traintracker.domain.TrainListing;
import com.traintracker.domain.TrainPairs;
import com.traintracker.simulation.SimulatedTrainDataProvider;
import com.traintracker.tracking.PositionEstimator;
import com.traintracker.tracking.TrainStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LateStartServiceTest {

    private final ManualClock clock = new ManualClock();
    private final SimulatedTrainDataProvider provider = new SimulatedTrainDataProvider(clock, 1);
    private final LateStartService lateStarts = new LateStartService(provider);

    @Test
    void knowsHowPairsAreNumbered() {
        assertEquals(Optional.of("12724"), TrainPairs.partnerOf("12723"));
        assertEquals(Optional.of("12723"), TrainPairs.partnerOf("12724"));
        assertEquals(Optional.empty(), TrainPairs.partnerOf("7-SPL"));
    }

    @Test
    void warnsHoursAheadAndIsRight() {
        String number = "00106"; // Its partner, 00105, always comes in hours late.
        Instant start = provider.runs(number, clock.now.plus(Duration.ofHours(6)), clock.now.plus(Duration.ofDays(4))).getFirst();
        clock.now = start.minus(Duration.ofHours(2));
        LateStart warning = lateStarts.check(number, start).orElseThrow();

        assertEquals("00105", warning.number());
        assertTrue(warning.likelyDelay().toHours() >= 2, "only " + warning.likelyDelay());
        clock.now = start.plus(Duration.ofHours(8));
        var position = new PositionEstimator().estimate(provider.journey(number, start).orElseThrow(), clock.now);
        assertEquals(TrainStatus.RUNNING, position.status());
        LateStart afterwards = lateStarts.check(number, start).orElseThrow();
        assertTrue(afterwards.arrived());
        Instant left = provider.journey(number, start).orElseThrow().actual()
                .get(provider.findTrain(number).orElseThrow().origin().code()).departure();
        assertTrue(Duration.between(afterwards.likelyStart(), left).abs().toMinutes() < 20,
                "expected " + afterwards.likelyStart() + " but left " + left);
    }

    @Test
    void saysNothingLongBefore() {
        Instant start = provider.runs("00106", clock.now.plus(Duration.ofHours(6)), clock.now.plus(Duration.ofDays(4))).getFirst();
        clock.now = start.minus(Duration.ofHours(7));
        assertTrue(lateStarts.check("00106", start).isEmpty());
    }

    @Test
    void neverBlamesATrainThatEndsSomewhereElse() {
        for (TrainListing train : provider.allTrains()) {
            lateStarts.check(train.number()).ifPresent(late ->
                    assertEquals(train.from(), late.station()));
        }
        assertTrue(lateStarts.check("00001").isEmpty()); // 00002 runs on another line.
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
