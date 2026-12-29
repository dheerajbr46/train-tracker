package com.traintracker.alerts;

import java.time.Instant;
import java.util.UUID;

/** Something a traveller was told. */
public record Alert(UUID tripId, String key, Kind kind, String title, String body, Instant raisedAt) {

    public enum Kind {
        CANCELLED, CHANGED, LATE_START, LATE, REFUND, PLATFORM, LEAVE_NOW, BOARD_SOON, GET_OFF_SOON
    }
}
