package com.traintracker.domain;

import java.time.Instant;

/**
 * One train at one station, as on the board there. Times are null where the train starts or ends.
 *
 * @param from     name of its first station, or null if unknown
 * @param to       name of its last station, or null if unknown
 * @param platform expected platform, or null if unknown
 */
public record BoardEntry(String number, String name, TrainType type, String from, String to,
                         Instant scheduledArrival, Instant expectedArrival,
                         Instant scheduledDeparture, Instant expectedDeparture,
                         String platform, Status status) {

    public enum Status {
        /** Only the timetable is known. */
        SCHEDULED,
        EXPECTED, AT_STATION, DEPARTED, CANCELLED
    }

    /** When it matters to somebody waiting: arrival, or departure where the train starts. */
    public Instant expected() {
        return expectedArrival == null ? expectedDeparture : expectedArrival;
    }
}
