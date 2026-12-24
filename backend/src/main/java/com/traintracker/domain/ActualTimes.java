package com.traintracker.domain;

import java.time.Instant;

/** When a train was really at a stop. Either may be null if it hasn't happened or wasn't reported. */
public record ActualTimes(Instant arrival, Instant departure) {
}
