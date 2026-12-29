package com.traintracker.trips;

public enum TripStage {
    /** The train hasn't started, or it's too early to follow it. */
    UPCOMING,
    /** The train is running, but hasn't reached the boarding station. */
    ON_THE_WAY,
    /** The train is standing at the boarding station. */
    BOARDING,
    /** The train has left the boarding station. */
    ON_BOARD,
    COMPLETED,
    /** The train never ran. Set at the time it would have left its first station. */
    CANCELLED;

    public boolean isFinished() {
        return this == COMPLETED || this == CANCELLED;
    }
}
