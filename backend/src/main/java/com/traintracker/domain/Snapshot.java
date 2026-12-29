package com.traintracker.domain;

import java.time.Instant;
import java.util.List;

/** Where every running train was at one moment. */
public record Snapshot(Instant at, List<MapTrain> trains) {
}
