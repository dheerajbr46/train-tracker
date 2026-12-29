package com.traintracker.tracking;

import com.traintracker.domain.ActualTimes;
import com.traintracker.domain.Journey;
import com.traintracker.domain.Observation;
import com.traintracker.domain.Stop;
import com.traintracker.domain.Timetable;
import com.traintracker.domain.Train;
import com.traintracker.tracking.TrainPosition.StopTime;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Works out where a train is now from its last report.
 *
 * <p>The last report tells us how late the train is. We assume it stays that late and read its position
 * off the timetable. This is deliberately simple: it never claims a delay will be recovered.
 */
public final class PositionEstimator {

    static final Duration LIVE_LIMIT = Duration.ofMinutes(5);
    static final Duration ESTIMATE_LIMIT = Duration.ofMinutes(20);

    private static final double ARRIVED_TOLERANCE_KM = 0.3;

    public TrainPosition estimate(Journey journey, Instant now) {
        Train train = journey.train();
        Timetable timetable = new Timetable(train);
        Observation latest = journey.latest();

        Duration delay = latest == null ? Duration.ZERO
                : isHeldAtOrigin(journey, latest, now) ? Duration.between(journey.scheduledStart(), now).plusSeconds(1)
                : delayAt(journey, timetable, latest);
        Duration effective = Duration.between(journey.scheduledStart(), now).minus(delay);

        double km = timetable.kmAt(effective);
        if (latest != null) {
            km = Math.max(km, latest.km());
        }
        int nextStop = nextStopIndex(train, effective);
        TrainStatus status = status(train, latest, effective, km, timetable.speedKmphAt(effective));
        double speed = status == TrainStatus.RUNNING ? timetable.speedKmphAt(effective) : 0;

        return new TrainPosition(status, quality(train, latest, now), km, speed, delay, now,
                latest == null ? null : latest.observedAt(), nextStop,
                stopTimes(journey, delay));
    }

    /**
     * A train still at its first station after its time has something holding it there. It stays put until a
     * report says it left, rather than setting off on the map after every report.
     */
    private static boolean isHeldAtOrigin(Journey journey, Observation latest, Instant now) {
        return latest.km() <= journey.train().origin().km()
                && latest.observedAt().isAfter(journey.scheduledStart())
                && !now.isAfter(latest.observedAt().plus(ESTIMATE_LIMIT));
    }

    /** Positive when late. A train waiting inside its scheduled halt is on time. */
    private static Duration delayAt(Journey journey, Timetable timetable, Observation observation) {
        Duration elapsed = Duration.between(journey.scheduledStart(), observation.observedAt());
        Timetable.Window window = timetable.windowAt(observation.km());
        if (elapsed.compareTo(window.latest()) > 0) {
            return elapsed.minus(window.latest());
        }
        // Early running is ignored at the origin, where the train is simply waiting to start.
        if (elapsed.compareTo(window.earliest()) < 0 && observation.km() > journey.train().origin().km()) {
            return elapsed.minus(window.earliest());
        }
        return Duration.ZERO;
    }

    private static int nextStopIndex(Train train, Duration effective) {
        List<Stop> stops = train.stops();
        for (int i = 1; i < stops.size(); i++) {
            if (effective.compareTo(stops.get(i).arrival()) < 0) {
                return i;
            }
        }
        return stops.size() - 1;
    }

    private static TrainStatus status(Train train, Observation latest, Duration effective, double km, double speed) {
        if (km >= train.destination().km() - ARRIVED_TOLERANCE_KM) {
            return TrainStatus.ARRIVED;
        }
        boolean hasLeft = latest != null && latest.km() > train.origin().km();
        if (!hasLeft && effective.compareTo(train.origin().departure()) < 0) {
            return TrainStatus.NOT_STARTED;
        }
        return speed > 0 ? TrainStatus.RUNNING : TrainStatus.AT_STATION;
    }

    private static Quality quality(Train train, Observation latest, Instant now) {
        if (latest == null) {
            return Quality.STALE;
        }
        if (latest.km() >= train.destination().km() - ARRIVED_TOLERANCE_KM) {
            return Quality.LIVE; // It has arrived, so an old report is still right.
        }
        Duration age = Duration.between(latest.observedAt(), now);
        if (age.compareTo(LIVE_LIMIT) <= 0) {
            return Quality.LIVE;
        }
        return age.compareTo(ESTIMATE_LIMIT) <= 0 ? Quality.ESTIMATED : Quality.STALE;
    }

    private static List<StopTime> stopTimes(Journey journey, Duration delay) {
        return journey.train().stops().stream()
                .map(stop -> stopTime(stop, journey.scheduledStart(), delay, journey.actual().get(stop.code())))
                .toList();
    }

    /** What really happened replaces what we would have expected. */
    private static StopTime stopTime(Stop stop, Instant start, Duration delay, ActualTimes actual) {
        Instant arrival = start.plus(stop.arrival());
        Instant departure = start.plus(stop.departure());
        Instant actualArrival = actual == null ? null : actual.arrival();
        Instant actualDeparture = actual == null ? null : actual.departure();
        return new StopTime(stop.code(),
                arrival, actualArrival == null ? arrival.plus(delay) : actualArrival,
                departure, actualDeparture == null ? departure.plus(delay) : actualDeparture,
                stop.platform(), actualArrival != null || actualDeparture != null);
    }
}
