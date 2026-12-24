package com.traintracker.domain;

import java.time.Instant;

/**
 * One report of where a train was: distance along its route, and when it was seen there.
 * At the destination this must be the arrival time. A later time would count waiting there as delay.
 */
public record Observation(double km, Instant observedAt) {
}
