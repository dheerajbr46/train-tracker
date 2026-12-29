package com.traintracker.trips;

import com.traintracker.domain.TrainType;

import java.time.Instant;
import java.util.UUID;

/**
 * Somebody's journey on one run of a train.
 *
 * @param ownerHash       identifies who saved it, without storing their key
 * @param runStart        when this run leaves the train's first station
 * @param actualDeparture when the train really left the boarding station, or null if that wasn't reported
 * @param actualArrival   when the train really reached the destination, or null if that wasn't reported
 * @param announcedPlatform the last platform the traveller was told, or null
 * @param leaveMinutes    how long before the train to remind the traveller to set off, or null for never
 * @param shareHash       identifies the link this trip is shared with, or null if it isn't shared
 */
public record Trip(
        UUID id, String ownerHash, String source,
        String trainNumber, String trainName, TrainType trainType, Instant runStart,
        Place boarding, Place destination, double distanceKm, TripStage stage,
        Instant scheduledDeparture, Instant scheduledArrival,
        Instant expectedDeparture, Instant expectedArrival,
        Instant actualDeparture, Instant actualArrival,
        String announcedPlatform, Integer leaveMinutes, String shareHash) {

    public record Place(String code, String name) {
    }

    Trip with(TripProgress progress) {
        return new Trip(id, ownerHash, source, trainNumber, trainName, trainType, runStart, boarding, destination,
                distanceKm, progress.stage(), scheduledDeparture, scheduledArrival,
                progress.expectedDeparture(), progress.expectedArrival(),
                // A time that was recorded once is kept, even if the source later stops sending it.
                progress.actualDeparture() == null ? actualDeparture : progress.actualDeparture(),
                progress.actualArrival() == null ? actualArrival : progress.actualArrival(),
                announcedPlatform, leaveMinutes, shareHash);
    }

    Trip cancelled() {
        return new Trip(id, ownerHash, source, trainNumber, trainName, trainType, runStart, boarding, destination,
                distanceKm, TripStage.CANCELLED, scheduledDeparture, scheduledArrival, scheduledDeparture,
                scheduledArrival, null, null, announcedPlatform, leaveMinutes, shareHash);
    }
}
