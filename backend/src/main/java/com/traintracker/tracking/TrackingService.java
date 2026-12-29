package com.traintracker.tracking;

import com.traintracker.domain.Area;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainListing;
import com.traintracker.domain.TrainType;
import com.traintracker.domain.UsualDelays;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class TrackingService {

    private static final int MAX_RESULTS = 40;
    private static final int MAX_ON_MAP = 2000;

    private final TrainDataProvider provider;
    private final PositionEstimator estimator;

    public TrackingService(TrainDataProvider provider, PositionEstimator estimator) {
        this.provider = provider;
        this.estimator = estimator;
    }

    public List<TrainListing> search(String query) {
        return provider.search(query.strip(), MAX_RESULTS);
    }

    /**
     * Trains in one part of the map. A crowded area shows its best-known kinds first, and always the same
     * ones, so trains don't flicker in and out between updates.
     *
     * @param types only these kinds, or all if empty
     */
    public MapView trainsIn(Area area, Set<TrainType> types) {
        List<MapTrain> inside = provider.runningTrains().stream()
                .filter(train -> types.isEmpty() || types.contains(train.type()))
                .filter(train -> area.contains(train.location()))
                .sorted(Comparator.comparing(MapTrain::type).thenComparing(MapTrain::number))
                .toList();
        return new MapView(inside.stream().limit(MAX_ON_MAP).toList(), inside.size(), provider.clockRate());
    }

    public Optional<Train> findTrain(String number) {
        return provider.findTrain(number);
    }

    public Optional<TrainPosition> currentPosition(String number) {
        return provider.currentJourney(number)
                .map(journey -> estimator.estimate(journey, provider.clock().instant()));
    }

    public Optional<UsualDelays> usualDelays(String number) {
        return provider.findTrain(number).flatMap(train -> provider.usualDelays(number));
    }

    public double clockRate() {
        return provider.clockRate();
    }

    public boolean simulated() {
        return provider.simulated();
    }
}
