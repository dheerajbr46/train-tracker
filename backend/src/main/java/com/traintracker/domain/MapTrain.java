package com.traintracker.domain;

/**
 * A running train as shown among many others on the map.
 *
 * @param heading     direction of travel in degrees clockwise from north
 * @param nextStation name of the next stop
 */
public record MapTrain(String number, String name, TrainType type, GeoPoint location, double heading,
                       String nextStation) {
}
