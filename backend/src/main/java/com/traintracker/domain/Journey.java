package com.traintracker.domain;

import java.time.Instant;

/**
 * One run of a train on one day.
 *
 * @param latest most recent report, or null if the train has not reported yet
 */
public record Journey(Train train, Instant scheduledStart, Observation latest) {
}
