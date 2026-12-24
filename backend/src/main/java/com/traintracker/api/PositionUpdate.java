package com.traintracker.api;

import com.traintracker.tracking.Quality;
import com.traintracker.tracking.TrainPosition;
import com.traintracker.tracking.TrainStatus;

import java.time.Instant;
import java.util.List;

/** One live update. All times are epoch milliseconds. */
public record PositionUpdate(
        TrainStatus status,
        Quality quality,
        double km,
        double speedKmph,
        long delayMs,
        long asOf,
        double clockRate,
        Long observedAt,
        int nextStopIndex,
        List<StopTimeView> stops) {

    public record StopTimeView(long scheduledArrival, long expectedArrival,
                               long scheduledDeparture, long expectedDeparture, String platform,
                               boolean recorded) {
    }

    public static PositionUpdate of(TrainPosition position, double clockRate) {
        List<StopTimeView> stops = position.stops().stream()
                .map(stop -> new StopTimeView(
                        stop.scheduledArrival().toEpochMilli(), stop.expectedArrival().toEpochMilli(),
                        stop.scheduledDeparture().toEpochMilli(), stop.expectedDeparture().toEpochMilli(), stop.platform(),
                        stop.recorded()))
                .toList();
        Instant observedAt = position.observedAt();
        return new PositionUpdate(position.status(), position.quality(), position.km(), position.speedKmph(),
                position.delay().toMillis(), position.asOf().toEpochMilli(), clockRate,
                observedAt == null ? null : observedAt.toEpochMilli(), position.nextStopIndex(), stops);
    }
}
