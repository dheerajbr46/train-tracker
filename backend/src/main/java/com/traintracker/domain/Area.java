package com.traintracker.domain;

/** The part of the map somebody is looking at. */
public record Area(double south, double west, double north, double east) {

    public boolean contains(GeoPoint point) {
        return point.lat() >= south && point.lat() <= north && point.lng() >= west && point.lng() <= east;
    }
}
