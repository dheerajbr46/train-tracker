package com.traintracker.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * A train that goes from one station to another.
 *
 * @param delay how late it is at the first station, or null if that isn't known yet
 */
public record Connection(String number, String name, TrainType type, Instant departure, Instant arrival, double km,
                         Duration delay, boolean cancelled) {
}
