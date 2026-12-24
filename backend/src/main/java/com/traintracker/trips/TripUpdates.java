package com.traintracker.trips;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Keeps trips up to date in the background. The data source decides how often this costs a request. */
@Component
class TripUpdates {

    private final TripService trips;

    TripUpdates(TripService trips) {
        this.trips = trips;
    }

    @Scheduled(fixedDelayString = "${tracker.trip-update-interval}")
    void update() {
        trips.updateAll();
    }
}
