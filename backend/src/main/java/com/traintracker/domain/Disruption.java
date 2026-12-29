package com.traintracker.domain;

import java.time.LocalDate;

/**
 * A run that won't go as the timetable says.
 *
 * @param startDate the day the run leaves its first station
 * @param message   the source's own explanation, or null
 */
public record Disruption(String number, String name, TrainType type, String from, String to, LocalDate startDate,
                         Kind kind, String message) {

    /** Worst first. */
    public enum Kind {
        CANCELLED, PARTLY_CANCELLED, DIVERTED, RESCHEDULED, OTHER
    }
}
