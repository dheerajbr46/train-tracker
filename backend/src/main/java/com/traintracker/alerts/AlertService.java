package com.traintracker.alerts;

import com.traintracker.trips.TripService;
import com.traintracker.trips.TripService.TrackedTrip;

import java.util.Set;
import java.util.stream.Collectors;

/** Follows every trip in the background, and tells travellers what they need to know, once. */
public class AlertService {

    private static final System.Logger log = System.getLogger(AlertService.class.getName());

    private final TripService trips;
    private final AlertRepository repository;
    private final Notifier notifier;
    private final AlertRules rules = new AlertRules();

    public AlertService(TripService trips, AlertRepository repository, Notifier notifier) {
        this.trips = trips;
        this.repository = repository;
        this.notifier = notifier;
    }

    /** Moves all trips on, whether or not anybody has the app open. Must not run twice at the same time. */
    public void update() {
        for (TrackedTrip tracked : trips.updateAll()) {
            try {
                raise(tracked);
            } catch (RuntimeException e) {
                // One trip's trouble must not cost others their alerts.
                log.log(System.Logger.Level.WARNING, "Could not raise alerts for a trip on train "
                        + tracked.trip().trainNumber(), e);
            }
        }
    }

    private void raise(TrackedTrip tracked) {
        Set<String> told = repository.findByTrip(tracked.trip().id()).stream().map(Alert::key).collect(Collectors.toSet());
        for (Alert alert : rules.due(tracked, told, trips.now())) {
            repository.insert(alert);
            notifier.send(tracked.trip().ownerHash(), alert);
        }
        trips.platformAnnounced(tracked);
    }
}
