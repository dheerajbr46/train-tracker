package com.traintracker.trips;

import java.util.List;
import java.util.UUID;

public interface TripRepository {

    void insert(Trip trip);

    /** Saves the stage and times. Everything else about a trip is fixed. */
    void updateProgress(Trip trip);

    /** All trips somebody saved, soonest departure first. */
    List<Trip> findByOwner(String ownerHash, String source);

    /** Everybody's trips that aren't completed. */
    List<Trip> findUnfinished(String source);

    /** Deletes a trip if it belongs to this owner, and says whether it did. */
    boolean delete(UUID id, String ownerHash);
}
