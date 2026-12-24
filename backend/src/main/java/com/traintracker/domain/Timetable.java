package com.traintracker.domain;

import java.time.Duration;
import java.util.List;

/** Converts between "time since scheduled start" and "distance along the route" for an on-time train. */
public final class Timetable {

    private static final double MILLIS_PER_HOUR = 3_600_000.0;

    private final List<Stop> stops;

    public Timetable(Train train) {
        this.stops = train.stops();
    }

    public double kmAt(Duration elapsed) {
        if (elapsed.compareTo(stops.getFirst().departure()) <= 0) {
            return stops.getFirst().km();
        }
        for (int i = 1; i < stops.size(); i++) {
            Stop from = stops.get(i - 1);
            Stop to = stops.get(i);
            if (elapsed.compareTo(to.arrival()) < 0) {
                double fraction = (double) elapsed.minus(from.departure()).toMillis()
                        / to.arrival().minus(from.departure()).toMillis();
                return from.km() + fraction * (to.km() - from.km());
            }
            if (elapsed.compareTo(to.departure()) <= 0) {
                return to.km();
            }
        }
        return stops.getLast().km();
    }

    /** Average scheduled speed at this moment; zero while the train should be standing at a station. */
    public double speedKmphAt(Duration elapsed) {
        for (int i = 1; i < stops.size(); i++) {
            Stop from = stops.get(i - 1);
            Stop to = stops.get(i);
            if (elapsed.compareTo(from.departure()) >= 0 && elapsed.compareTo(to.arrival()) < 0) {
                return (to.km() - from.km()) / (to.arrival().minus(from.departure()).toMillis() / MILLIS_PER_HOUR);
            }
        }
        return 0;
    }

    /** When an on-time train is at this point. At a station this is a window, because the train waits there. */
    public Window windowAt(double km) {
        for (int i = 0; i < stops.size(); i++) {
            Stop stop = stops.get(i);
            if (Math.abs(stop.km() - km) < STATION_RADIUS_KM) {
                return new Window(stop.arrival(), stop.departure());
            }
            if (i > 0 && km < stop.km()) {
                Stop from = stops.get(i - 1);
                double fraction = Math.max(0, (km - from.km()) / (stop.km() - from.km()));
                long travelMillis = stop.arrival().minus(from.departure()).toMillis();
                Duration at = from.departure().plusMillis(Math.round(fraction * travelMillis));
                return new Window(at, at);
            }
        }
        Stop last = stops.getLast();
        return new Window(last.arrival(), last.departure());
    }

    private static final double STATION_RADIUS_KM = 0.3;

    public record Window(Duration earliest, Duration latest) {
    }
}
