package com.traintracker.trips;

import com.traintracker.alerts.AlertService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Keeps trips up to date and raises alerts in the background. The data source decides how often this costs a request. */
@Component
class TripUpdates {

    private final AlertService alerts;

    TripUpdates(AlertService alerts) {
        this.alerts = alerts;
    }

    @Scheduled(fixedDelayString = "${tracker.trip-update-interval}")
    void update() {
        alerts.update();
    }
}
