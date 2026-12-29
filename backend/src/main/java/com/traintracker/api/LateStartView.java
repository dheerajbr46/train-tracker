package com.traintracker.api;

import com.traintracker.domain.TrainType;
import com.traintracker.start.LateStart;
import com.traintracker.tracking.Quality;

/** The train that likely becomes this one. All times are epoch milliseconds. */
public record LateStartView(String number, String name, TrainType type, String from, String station,
                            long scheduledArrival, long expectedArrival, boolean arrived, String nextStation,
                            Quality quality, long scheduledStart, long likelyStart) {

    public static LateStartView of(LateStart start) {
        return new LateStartView(start.number(), start.name(), start.type(), start.from(), start.station(),
                start.scheduledArrival().toEpochMilli(), start.expectedArrival().toEpochMilli(), start.arrived(),
                start.nextStation(), start.quality(), start.scheduledStart().toEpochMilli(),
                start.likelyStart().toEpochMilli());
    }
}
