package com.traintracker.trips;

import com.traintracker.tracking.Quality;

import java.time.Duration;
import java.time.Instant;

/**
 * How a trip is going right now.
 *
 * @param expectedAtBoarding when the train reaches the boarding station, which is before it leaves
 * @param nextStop           the train's next stop, or null if it isn't between stations
 * @param stopsToGo          stops left until the station that matters now: boarding, then destination
 */
public record TripProgress(
        TripStage stage, Quality quality, Duration delay,
        Instant expectedAtBoarding, Instant expectedDeparture, Instant expectedArrival,
        Instant actualDeparture, Instant actualArrival,
        String boardingPlatform, String destinationPlatform,
        String nextStop, int stopsToGo) {
}
