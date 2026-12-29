package com.traintracker.start;

import com.traintracker.domain.TrainType;
import com.traintracker.tracking.Quality;

import java.time.Duration;
import java.time.Instant;

/**
 * The train that probably becomes this one after it arrives, and what that means for this one's start.
 *
 * @param from        name of the station the incoming train started from
 * @param nextStation where it is heading next, or null if it isn't moving
 * @param likelyStart when this train can probably leave, never before its timetable
 */
public record LateStart(String number, String name, TrainType type, String from, String station,
                        Instant scheduledArrival, Instant expectedArrival, boolean arrived, String nextStation,
                        Quality quality, Instant scheduledStart, Instant likelyStart) {

    public Duration likelyDelay() {
        return Duration.between(scheduledStart, likelyStart);
    }
}
