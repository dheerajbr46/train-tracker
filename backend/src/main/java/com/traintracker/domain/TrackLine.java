package com.traintracker.domain;

import java.util.Arrays;
import java.util.List;

/** A track line that converts between distances along it and points on the map. */
public final class TrackLine {

    private static final double KM_PER_DEGREE = 111.195;

    private final List<GeoPoint> points;
    private final double[] km;

    public TrackLine(List<GeoPoint> points) {
        this.points = points;
        this.km = new double[points.size()];
        for (int i = 1; i < km.length; i++) {
            km[i] = km[i - 1] + points.get(i - 1).distanceKmTo(points.get(i));
        }
    }

    public double lengthKm() {
        return km[km.length - 1];
    }

    public GeoPoint pointAt(double distance) {
        int i = segmentAt(distance);
        double segment = km[i] - km[i - 1];
        double fraction = segment == 0 ? 0 : Math.clamp((distance - km[i - 1]) / segment, 0, 1);
        return points.get(i - 1).towards(points.get(i), fraction);
    }

    /** Direction of travel in degrees clockwise from north. */
    public double headingAt(double distance) {
        int i = segmentAt(distance);
        return points.get(i - 1).headingTo(points.get(i));
    }

    private int segmentAt(double distance) {
        int found = Arrays.binarySearch(km, distance);
        return Math.clamp(found >= 0 ? found + 1 : -found - 1, 1, km.length - 1);
    }

    /**
     * Distance along the line of the point closest to {@code station}, looking only between two distances.
     * The limits stop a line that passes near itself from matching the wrong stretch.
     */
    public double locate(GeoPoint station, double fromKm, double toKm) {
        double best = fromKm;
        double bestGap = Double.MAX_VALUE;
        for (int i = 1; i < km.length; i++) {
            if (km[i] < fromKm || km[i - 1] > toKm) {
                continue;
            }
            double fraction = closestFraction(points.get(i - 1), points.get(i), station);
            double gap = points.get(i - 1).towards(points.get(i), fraction).distanceKmTo(station);
            if (gap < bestGap) {
                bestGap = gap;
                best = km[i - 1] + fraction * (km[i] - km[i - 1]);
            }
        }
        return Math.clamp(best, fromKm, Math.max(fromKm, toKm));
    }

    private static double closestFraction(GeoPoint a, GeoPoint b, GeoPoint p) {
        double lngScale = KM_PER_DEGREE * Math.cos(Math.toRadians(p.lat()));
        double dx = (b.lng() - a.lng()) * lngScale;
        double dy = (b.lat() - a.lat()) * KM_PER_DEGREE;
        double px = (p.lng() - a.lng()) * lngScale;
        double py = (p.lat() - a.lat()) * KM_PER_DEGREE;
        double lengthSquared = dx * dx + dy * dy;
        return lengthSquared == 0 ? 0 : Math.clamp((px * dx + py * dy) / lengthSquared, 0, 1);
    }
}
