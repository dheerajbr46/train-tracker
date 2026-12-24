package com.traintracker.tracking;

/** How far a position can be trusted. Always shown to the user. */
public enum Quality {
    /** Based on a recent report. */
    LIVE,
    /** Projected from an older report. */
    ESTIMATED,
    /** The last report is too old, or there has been none; this is little more than the timetable. */
    STALE
}
