package com.traintracker.domain;

import java.time.Instant;
import java.util.Map;

/**
 * One run of a train on one day.
 *
 * @param latest most recent report, or null if the train has not reported yet
 * @param actual recorded times by station code, for the stops where they are known
 */
public record Journey(Train train, Instant scheduledStart, Observation latest, Map<String, ActualTimes> actual) {

    public Journey {
        actual = Map.copyOf(actual);
    }

    public Journey(Train train, Instant scheduledStart, Observation latest) {
        this(train, scheduledStart, latest, Map.of());
    }
}
