package com.traintracker.tracking;

import com.traintracker.domain.Journey;
import com.traintracker.domain.Stop;
import com.traintracker.tracking.TrainPosition.StopTime;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Decides how long to wait before asking for a train's position again. Fresh data matters most near a
 * station, and least in the middle of a long run, where the estimate barely changes.
 */
public final class RefreshPolicy {

    private static final Duration NEAR = Duration.ofMinutes(10);
    private static final Duration FAR = Duration.ofMinutes(30);
    /** Local trains are always near a station, so "near" would mean asking constantly. */
    private static final Duration SHORT_HOP = Duration.ofMinutes(20);
    /** Long enough to cost nothing, short enough to notice the train's next run. */
    private static final Duration AFTER_ARRIVAL = Duration.ofHours(3);

    private final PositionEstimator estimator = new PositionEstimator();
    private final Duration nearStation;
    private final Duration normal;
    private final Duration farFromStation;

    public RefreshPolicy(Duration nearStation, Duration normal, Duration farFromStation) {
        if (nearStation.compareTo(normal) > 0 || normal.compareTo(farFromStation) > 0) {
            throw new IllegalArgumentException("Intervals must grow with distance from the station");
        }
        this.nearStation = nearStation;
        this.normal = normal;
        this.farFromStation = farFromStation;
    }

    /** What to use when nothing is known about the train, for example after a failed request. */
    public Duration normal() {
        return normal;
    }

    public Duration nextRefresh(Journey journey, Instant now) {
        if (journey.latest() == null) {
            return normal;
        }
        TrainPosition position = estimator.estimate(journey, now);
        if (position.status() == TrainStatus.ARRIVED) {
            return AFTER_ARRIVAL;
        }
        Duration wait = Duration.between(now, nextEvent(position));
        if (wait.compareTo(FAR) > 0) {
            return farFromStation;
        }
        return wait.compareTo(NEAR) > 0 || isShortHop(journey.train().stops(), position.nextStopIndex())
                ? normal : nearStation;
    }

    /** The next arrival, or the departure if the train is standing at a station. */
    private static Instant nextEvent(TrainPosition position) {
        List<StopTime> stops = position.stops();
        return switch (position.status()) {
            case NOT_STARTED -> stops.getFirst().expectedDeparture();
            case AT_STATION -> stops.get(position.nextStopIndex() - 1).expectedDeparture();
            case RUNNING, ARRIVED -> stops.get(position.nextStopIndex()).expectedArrival();
        };
    }

    private static boolean isShortHop(List<Stop> stops, int nextStop) {
        Duration hop = stops.get(nextStop).arrival().minus(stops.get(nextStop - 1).departure());
        return hop.compareTo(SHORT_HOP) < 0;
    }
}
