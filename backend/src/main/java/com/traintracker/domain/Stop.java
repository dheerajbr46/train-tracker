package com.traintracker.domain;

import java.time.Duration;

/**
 * A scheduled halt. Times are offsets from the train's departure at its first station.
 *
 * @param platform expected platform, or null if unknown. It can change until the train arrives
 */
public record Stop(String code, String name, GeoPoint location, double km, Duration arrival, Duration departure,
                   String platform) {

    public Stop {
        if (departure.compareTo(arrival) < 0) {
            throw new IllegalArgumentException("Departure is before arrival at " + code);
        }
    }

    public Stop withPlatform(String newPlatform) {
        return new Stop(code, name, location, km, arrival, departure, newPlatform);
    }
}
