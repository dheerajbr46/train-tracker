package com.traintracker.alerts;

import com.traintracker.alerts.Alert.Kind;
import com.traintracker.domain.Disruption;
import com.traintracker.start.LateStart;
import com.traintracker.tracking.Quality;
import com.traintracker.trips.Trip;
import com.traintracker.trips.TripProgress;
import com.traintracker.trips.TripStage;
import com.traintracker.trips.TripService.TrackedTrip;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Decides what a traveller should be told right now. Each alert has something to do or decide, because people
 * switch off an app that chatters.
 */
public final class AlertRules {

    /** Told again only when it gets clearly worse. */
    private static final List<Integer> LATE_STEPS = List.of(180, 120, 60, 30);
    /** From here on, a traveller who doesn't go gets the whole fare back. */
    public static final Duration REFUND_FROM = Duration.ofHours(3);
    static final Duration BOARD_SOON = Duration.ofMinutes(10);
    static final Duration GET_OFF_SOON = Duration.ofMinutes(20);

    private static final DateTimeFormatter CLOCK =
            DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    /** @param told keys of alerts already raised for this trip */
    public List<Alert> due(TrackedTrip tracked, Set<String> told, Instant now) {
        List<Alert> alerts = new ArrayList<>();
        Trip trip = tracked.trip();
        if (trip.stage().isFinished()) {
            return alerts;
        }
        if (tracked.disruption() != null) {
            add(alerts, disruption(trip, tracked.disruption(), now), told);
            if (tracked.disruption().kind() == Disruption.Kind.CANCELLED) {
                return alerts; // Nothing else matters for a train that isn't coming.
            }
        }
        if (trip.stage() == TripStage.UPCOMING) {
            lateStart(alerts, trip, tracked.lateStart(), told, now);
        }
        TripProgress progress = tracked.progress();
        if (progress != null) {
            beforeBoarding(alerts, trip, progress, told, now);
            onBoard(alerts, trip, progress, told, now);
        }
        return alerts;
    }

    private static void beforeBoarding(List<Alert> alerts, Trip trip, TripProgress progress, Set<String> told, Instant now) {
        if (trip.stage() == TripStage.ON_BOARD) {
            return;
        }
        String station = trip.boarding().name();
        boolean trusted = progress.quality() != Quality.STALE;
        Duration late = Duration.between(trip.scheduledDeparture(), progress.expectedDeparture());
        if (trusted && late.compareTo(REFUND_FROM) > 0) {
            add(alerts, alert(trip, "refund", Kind.REFUND, trip.trainName() + " is " + words(late) + " late",
                    "If you decide not to travel, you can get the full fare back. File a TDR on IRCTC before the train "
                            + "leaves " + station + ". " + departure(trip, progress), now), told);
        } else if (trusted) {
            late(alerts, trip, "late-", late, departure(trip, progress), told, now);
        }
        String platform = progress.boardingPlatform();
        if (platform != null && trip.announcedPlatform() != null && !platform.equals(trip.announcedPlatform())) {
            add(alerts, alert(trip, "platform-" + platform, Kind.PLATFORM, "Platform changed to " + platform,
                    trip.trainName() + " is now expected on platform " + platform + " at " + station + ", not "
                            + trip.announcedPlatform() + ". Check the station boards.", now), told);
        }
        Duration wait = Duration.between(now, progress.expectedAtBoarding());
        if (trip.leaveMinutes() != null && wait.compareTo(Duration.ofMinutes(trip.leaveMinutes())) <= 0
                && wait.compareTo(BOARD_SOON) > 0) {
            add(alerts, alert(trip, "leave", Kind.LEAVE_NOW, "Time to set off for " + station,
                    trip.trainName() + " leaves at " + time(progress.expectedDeparture()) + platformText(platform) + ".",
                    now), told);
        }
        if (trip.stage() == TripStage.BOARDING || wait.compareTo(BOARD_SOON) <= 0 && trip.stage() == TripStage.ON_THE_WAY) {
            add(alerts, alert(trip, "board", Kind.BOARD_SOON,
                    trip.stage() == TripStage.BOARDING ? "Your train is at " + station : "Your train is almost at " + station,
                    trip.trainName() + ", expected at " + time(progress.expectedAtBoarding()) + platformText(platform)
                            + ". Platforms can change.", now), told);
        }
    }

    /** While the train still waits where it starts, any time would be made up. */
    private static String departure(Trip trip, TripProgress progress) {
        return trip.stage() == TripStage.UPCOMING ? "It hasn't left its first station yet."
                : "Now expected to leave " + trip.boarding().name() + " at " + time(progress.expectedDeparture()) + ".";
    }

    private static void onBoard(List<Alert> alerts, Trip trip, TripProgress progress, Set<String> told, Instant now) {
        if (trip.stage() != TripStage.ON_BOARD) {
            return;
        }
        String station = trip.destination().name();
        if (progress.quality() != Quality.STALE) {
            Duration late = Duration.between(trip.scheduledArrival(), progress.expectedArrival());
            // Somebody who boarded a late train already knows. Only news is worth an alert.
            boolean worse = late.compareTo(Duration.between(trip.scheduledDeparture(), progress.expectedDeparture())
                    .plusMinutes(30)) >= 0;
            if (worse) {
                late(alerts, trip, "arrive-late-", late,
                        "Now expected at " + station + " at " + time(progress.expectedArrival()) + ".", told, now);
            }
        }
        if (!now.isBefore(progress.expectedArrival().minus(GET_OFF_SOON))) {
            add(alerts, alert(trip, "get-off", Kind.GET_OFF_SOON, station + " is coming up",
                    "Expected at " + time(progress.expectedArrival()) + ". Get your things ready.", now), told);
        }
    }

    private static void lateStart(List<Alert> alerts, Trip trip, LateStart lateStart, Set<String> told, Instant now) {
        if (lateStart == null) {
            return;
        }
        Duration late = lateStart.likelyDelay();
        step(late, "start-", told).ifPresent(step -> alerts.add(alert(trip, "start-" + step, Kind.LATE_START,
                trip.trainName() + " will probably start late",
                "The train that likely becomes yours is running " + words(Duration.between(lateStart.scheduledArrival(),
                        lateStart.expectedArrival())) + " late. Yours may leave " + lateStart.station() + " around "
                        + time(lateStart.likelyStart()) + ". This can still change, so keep checking."
                        + (late.compareTo(REFUND_FROM) > 0 ? " If it's over 3 hours late and you don't go, the fare is refunded." : ""),
                now)));
    }

    private static Alert disruption(Trip trip, Disruption disruption, Instant now) {
        return switch (disruption.kind()) {
            case CANCELLED -> alert(trip, "cancelled", Kind.CANCELLED, "Your train is cancelled",
                    trip.trainName() + " (" + trip.trainNumber() + ") won't run. Open the app for other trains and your refund.", now);
            case PARTLY_CANCELLED -> changed(trip, "Your train won't run its whole route", disruption, now);
            case DIVERTED -> changed(trip, "Your train takes another route", disruption, now);
            case RESCHEDULED -> changed(trip, "Your train leaves at another time", disruption, now);
            case OTHER -> changed(trip, "Something changed for your train", disruption, now);
        };
    }

    private static Alert changed(Trip trip, String title, Disruption disruption, Instant now) {
        String reason = disruption.message() == null ? "" : " " + disruption.message() + ".";
        return alert(trip, disruption.kind().name().toLowerCase(Locale.ROOT), Kind.CHANGED, title,
                trip.trainName() + " (" + trip.trainNumber() + ")." + shortened(reason) + " Check that it still stops at "
                        + trip.boarding().name() + " and " + trip.destination().name() + ".", now);
    }

    private static void late(List<Alert> alerts, Trip trip, String prefix, Duration late, String body, Set<String> told, Instant now) {
        step(late, prefix, told).ifPresent(step -> alerts.add(alert(trip, prefix + step, Kind.LATE,
                trip.trainName() + " is " + words(late) + " late", body, now)));
    }

    /** The step a delay has reached, unless that or a worse one was already told. */
    private static Optional<Integer> step(Duration late, String prefix, Set<String> told) {
        for (int step : LATE_STEPS) {
            if (told.contains(prefix + step)) {
                return Optional.empty();
            }
            if (late.toMinutes() >= step) {
                return Optional.of(step);
            }
        }
        return Optional.empty();
    }

    private static void add(List<Alert> alerts, Alert alert, Set<String> told) {
        if (!told.contains(alert.key())) {
            alerts.add(alert);
        }
    }

    private static Alert alert(Trip trip, String key, Kind kind, String title, String body, Instant now) {
        return new Alert(trip.id(), key, kind, title, body, now);
    }

    private static String platformText(String platform) {
        return platform == null ? "" : ", platform " + platform;
    }

    private static String shortened(String text) {
        return text.length() <= 200 ? text : text.substring(0, 200) + "…";
    }

    private static String time(Instant instant) {
        return CLOCK.format(instant);
    }

    static String words(Duration duration) {
        long minutes = Math.max(0, duration.toMinutes());
        if (minutes < 60) {
            return minutes + " min";
        }
        return minutes % 60 == 0 ? minutes / 60 + " h" : minutes / 60 + " h " + minutes % 60 + " min";
    }
}
