package com.traintracker.trips;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TripRepository {

    void insert(Trip trip);

    /** Saves the stage and times. Everything else about a trip is fixed. */
    void updateProgress(Trip trip);

    /** All trips somebody saved, soonest departure first. */
    List<Trip> findByOwner(String ownerHash, String source);

    /** Everybody's trips that aren't over. */
    List<Trip> findUnfinished(String source);

    void updateAnnouncedPlatform(UUID id, String platform);

    /** Both of these change a trip only if it belongs to this owner, and say whether it did. */
    boolean updateLeaveMinutes(UUID id, String ownerHash, Integer minutes);

    boolean updateShare(UUID id, String ownerHash, String shareHash);

    Optional<Trip> findByShare(String shareHash, String source);

    /** Deletes a trip if it belongs to this owner, and says whether it did. */
    boolean delete(UUID id, String ownerHash);
}
