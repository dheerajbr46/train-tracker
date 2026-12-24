package com.traintracker.domain;

public record GeoPoint(double lat, double lng) {

    private static final double EARTH_RADIUS_KM = 6371.0088;

    public double distanceKmTo(GeoPoint other) {
        double dLat = Math.toRadians(other.lat - lat);
        double dLng = Math.toRadians(other.lng - lng);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(other.lat)) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(a));
    }

    /** The point this fraction of the way to {@code other}. Accurate enough over the length of a train route. */
    public GeoPoint towards(GeoPoint other, double fraction) {
        return new GeoPoint(lat + fraction * (other.lat - lat), lng + fraction * (other.lng - lng));
    }

    /** Direction to {@code other} in degrees clockwise from north. */
    public double headingTo(GeoPoint other) {
        double east = (other.lng - lng) * Math.cos(Math.toRadians(lat));
        return (Math.toDegrees(Math.atan2(east, other.lat - lat)) + 360) % 360;
    }
}
