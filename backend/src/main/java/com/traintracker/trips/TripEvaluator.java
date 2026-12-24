package com.traintracker.trips;

import com.traintracker.domain.ActualTimes;
import com.traintracker.domain.Journey;
import com.traintracker.domain.Stop;
import com.traintracker.tracking.PositionEstimator;
import com.traintracker.tracking.TrainPosition;
import com.traintracker.tracking.TrainPosition.StopTime;
import com.traintracker.tracking.TrainStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Turns a train's position into what it means for one traveller. */
public final class TripEvaluator {

    /** With no word from the train for this long after it should have arrived, the trip must be over. */
    static final Duration GIVE_UP_AFTER = Duration.ofHours(3);

    /** The exact arrival time can be reported a little after the train is first seen there. */
    static final Duration WAIT_FOR_ARRIVAL_TIME = Duration.ofMinutes(15);

    private static final double STATION_RADIUS_KM = 0.3;

    private final PositionEstimator estimator = new PositionEstimator();

    public TripProgress evaluate(Trip trip, Journey journey, Instant now) {
        List<Stop> stops = journey.train().stops();
        int boarding = indexOf(stops, trip.boarding().code());
        int destination = indexOf(stops, trip.destination().code());
        TrainPosition position = estimator.estimate(journey, now);
        StopTime atBoarding = position.stops().get(boarding);
        StopTime atDestination = position.stops().get(destination);

        ActualTimes boarded = journey.actual().get(trip.boarding().code());
        Instant arrival = actualArrival(journey, destination);
        TripStage stage = stage(journey, position, boarding, destination, arrival, atDestination.expectedArrival(), now);
        boolean moving = position.status() == TrainStatus.RUNNING;
        int target = stage == TripStage.ON_BOARD || stage == TripStage.BOARDING ? destination : boarding;

        return new TripProgress(stage, position.quality(), position.delay(),
                atBoarding.expectedArrival(), atBoarding.expectedDeparture(), atDestination.expectedArrival(),
                boarded == null ? null : boarded.departure(), arrival,
                atBoarding.platform(), atDestination.platform(),
                moving ? stops.get(position.nextStopIndex()).name() : null,
                stage == TripStage.COMPLETED ? 0 : Math.max(0, target - position.nextStopIndex() + 1));
    }

    private static TripStage stage(Journey journey, TrainPosition position, int boarding, int destination,
                                   Instant actualArrival, Instant expectedArrival, Instant now) {
        // Arrival needs a real report. An estimate alone would put a time in the history that nobody saw.
        double destinationKm = journey.train().stops().get(destination).km();
        boolean reportedThere = journey.latest() != null && journey.latest().km() >= destinationKm - STATION_RADIUS_KM;
        boolean timeSettled = actualArrival != null || now.isAfter(expectedArrival.plus(WAIT_FOR_ARRIVAL_TIME));
        if (reportedThere && timeSettled || now.isAfter(expectedArrival.plus(GIVE_UP_AFTER))) {
            return TripStage.COMPLETED;
        }
        if (position.status() == TrainStatus.NOT_STARTED) {
            return TripStage.UPCOMING;
        }
        int standingAt = position.status() == TrainStatus.AT_STATION ? position.nextStopIndex() - 1 : -1;
        if (standingAt == boarding) {
            return TripStage.BOARDING;
        }
        return position.nextStopIndex() > boarding ? TripStage.ON_BOARD : TripStage.ON_THE_WAY;
    }

    private static Instant actualArrival(Journey journey, int destination) {
        List<Stop> stops = journey.train().stops();
        ActualTimes recorded = journey.actual().get(stops.get(destination).code());
        if (recorded != null && recorded.arrival() != null) {
            return recorded.arrival();
        }
        // At the end of the line, the last report is timed at the arrival. See Observation.
        boolean atTerminus = destination == stops.size() - 1 && journey.latest() != null
                && journey.latest().km() >= stops.getLast().km();
        return atTerminus ? journey.latest().observedAt() : null;
    }

    static int indexOf(List<Stop> stops, String code) {
        for (int i = 0; i < stops.size(); i++) {
            if (stops.get(i).code().equals(code)) {
                return i;
            }
        }
        throw new InvalidTripException("The train doesn't stop at " + code);
    }
}
