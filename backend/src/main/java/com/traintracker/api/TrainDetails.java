package com.traintracker.api;

import com.traintracker.domain.GeoPoint;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainType;

import java.util.List;

/** What stays the same during a journey. Sent once, so live updates can stay small. */
public record TrainDetails(String number, String name, TrainType type, boolean simulated,
                           List<StopView> stops, List<GeoPoint> path) {

    public record StopView(String code, String name, double km, GeoPoint location) {
    }

    public static TrainDetails of(Train train, boolean simulated) {
        List<StopView> stops = train.stops().stream()
                .map(stop -> new StopView(stop.code(), stop.name(), stop.km(), stop.location()))
                .toList();
        return new TrainDetails(train.number(), train.name(), train.type(), simulated, stops, train.path());
    }
}
