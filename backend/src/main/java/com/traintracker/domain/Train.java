package com.traintracker.domain;

import java.util.List;

/** A train, its stops in running order, and the track line it follows. */
public record Train(String number, String name, TrainType type, List<Stop> stops, List<GeoPoint> path) {

    public Train {
        stops = List.copyOf(stops);
        path = List.copyOf(path);
        if (stops.size() < 2) {
            throw new IllegalArgumentException("A train needs at least two stops");
        }
        for (int i = 1; i < stops.size(); i++) {
            Stop previous = stops.get(i - 1);
            Stop current = stops.get(i);
            if (current.km() <= previous.km() || current.arrival().compareTo(previous.departure()) <= 0) {
                throw new IllegalArgumentException("Stops must move forward in distance and time at " + current.code());
            }
        }
    }

    public Stop origin() {
        return stops.getFirst();
    }

    public Stop destination() {
        return stops.getLast();
    }
}
