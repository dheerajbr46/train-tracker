package com.traintracker.tracking;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Where a train is at {@code asOf}.
 *
 * @param nextStopIndex index of the next stop to reach, or the last index once arrived
 */
public record TrainPosition(
        TrainStatus status,
        Quality quality,
        double km,
        double speedKmph,
        Duration delay,
        Instant asOf,
        Instant observedAt,
        int nextStopIndex,
        List<StopTime> stops) {

    /** @param recorded true if the "expected" times are what really happened */
    public record StopTime(String code, Instant scheduledArrival, Instant expectedArrival,
                           Instant scheduledDeparture, Instant expectedDeparture, String platform,
                           boolean recorded) {
    }
}
