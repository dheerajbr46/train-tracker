package com.traintracker.api;

import com.traintracker.alerts.Alert;
import com.traintracker.domain.Disruption;
import com.traintracker.domain.TrainType;
import com.traintracker.tracking.Quality;
import com.traintracker.trips.Trip;
import com.traintracker.trips.TripProgress;
import com.traintracker.trips.TripService.TrackedTrip;
import com.traintracker.trips.TripStage;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A trip for the app. All times are epoch milliseconds. */
public record TripView(
        UUID id, String trainNumber, String trainName, TrainType trainType,
        Trip.Place boarding, Trip.Place destination, double distanceKm, TripStage stage,
        long scheduledDeparture, long expectedDeparture, Long actualDeparture,
        long scheduledArrival, long expectedArrival, Long actualArrival,
        Live live, Change change, LateStartView lateStart,
        Integer leaveMinutes, boolean shared, List<AlertView> alerts) {

    /** Details that only exist while the train is being followed. */
    public record Live(Quality quality, long delayMs, long expectedAtBoarding, String boardingPlatform,
                       String destinationPlatform, String nextStop, int stopsToGo) {
    }

    /** What's announced for this run of the train. */
    public record Change(Disruption.Kind kind, String message) {
    }

    public record AlertView(Alert.Kind kind, String title, String body, long at) {

        static AlertView of(Alert alert) {
            return new AlertView(alert.kind(), alert.title(), alert.body(), alert.raisedAt().toEpochMilli());
        }
    }

    public static TripView of(TrackedTrip tracked, List<Alert> alerts) {
        Trip trip = tracked.trip();
        TripProgress progress = tracked.progress();
        Live live = progress == null ? null : new Live(progress.quality(), progress.delay().toMillis(),
                progress.expectedAtBoarding().toEpochMilli(), progress.boardingPlatform(), progress.destinationPlatform(),
                progress.nextStop(), progress.stopsToGo());
        return new TripView(trip.id(), trip.trainNumber(), trip.trainName(), trip.trainType(), trip.boarding(),
                trip.destination(), trip.distanceKm(), trip.stage(),
                trip.scheduledDeparture().toEpochMilli(), trip.expectedDeparture().toEpochMilli(), millis(trip.actualDeparture()),
                trip.scheduledArrival().toEpochMilli(), trip.expectedArrival().toEpochMilli(), millis(trip.actualArrival()),
                live, tracked.disruption() == null ? null
                        : new Change(tracked.disruption().kind(), tracked.disruption().message()),
                tracked.lateStart() == null ? null : LateStartView.of(tracked.lateStart()),
                trip.leaveMinutes(), trip.shareHash() != null, alerts.stream().map(AlertView::of).toList());
    }

    private static Long millis(Instant instant) {
        return instant == null ? null : instant.toEpochMilli();
    }
}
