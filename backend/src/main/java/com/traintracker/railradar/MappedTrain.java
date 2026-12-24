package com.traintracker.railradar;

import com.traintracker.domain.GeoPoint;
import com.traintracker.domain.Journey;
import com.traintracker.domain.Observation;
import com.traintracker.domain.Stop;
import com.traintracker.domain.TrackLine;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainType;
import com.traintracker.railradar.RailRadarApi.CurrentLocation;
import com.traintracker.railradar.RailRadarApi.Details;
import com.traintracker.railradar.RailRadarApi.Live;
import com.traintracker.railradar.RailRadarApi.RouteStop;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * RailRadar's data for one train, in this app's terms.
 *
 * <p>RailRadar gives distances by railway kilometre, which never quite match the length of the drawn line.
 * Stops are therefore placed by their coordinates, and live distances are converted stop by stop.
 */
final class MappedTrain {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final double SEARCH_MARGIN_KM = 15;

    private final Train train;
    private final LocalTime originDeparture;
    private final List<Double> railwayKm;

    private MappedTrain(Train train, LocalTime originDeparture, List<Double> railwayKm) {
        this.train = train;
        this.originDeparture = originDeparture;
        this.railwayKm = railwayKm;
    }

    Train train() {
        return train;
    }

    static MappedTrain from(Details details, RailRadarApi.RouteLine route) {
        List<RouteStop> halts = details.route().stream().filter(MappedTrain::isUsable).toList();
        if (halts.size() < 2) {
            throw new IllegalArgumentException("Too few stops with times and coordinates");
        }
        List<GeoPoint> path = path(route, halts);
        TrackLine line = new TrackLine(path);
        RouteStop origin = halts.getFirst();
        double totalRailwayKm = halts.getLast().distance() - origin.distance();
        Duration start = sinceMidnight(origin.departure(), origin.departureDay());

        List<Stop> stops = new ArrayList<>();
        List<Double> railwayKm = new ArrayList<>();
        for (RouteStop halt : halts) {
            boolean first = stops.isEmpty();
            GeoPoint location = new GeoPoint(halt.station().lat(), halt.station().lng());
            double guess = (halt.distance() - origin.distance()) / totalRailwayKm * line.lengthKm();
            double previousKm = first ? 0 : stops.getLast().km();
            double km = first ? 0 : line.locate(location, Math.max(previousKm, guess - SEARCH_MARGIN_KM),
                    Math.min(line.lengthKm(), guess + SEARCH_MARGIN_KM));

            Duration arrival = first ? Duration.ZERO
                    : sinceMidnight(halt.arrival(), halt.arrivalDay()).minus(start);
            Duration departure = first ? Duration.ZERO : halt.departure() == null ? arrival
                    : sinceMidnight(halt.departure(), halt.departureDay()).minus(start);

            boolean movesForward = first || km > previousKm && departure.compareTo(arrival) >= 0
                    && arrival.compareTo(stops.getLast().departure()) > 0;
            if (movesForward) {
                stops.add(new Stop(halt.station().code(), halt.station().name(), location, km, arrival, departure,
                        halt.platform()));
                railwayKm.add(halt.distance());
            }
        }
        RailRadarApi.TrainInfo info = details.train();
        TrainType type = TrainType.classify(info.type(), info.name(), info.number());
        return new MappedTrain(new Train(info.number(), info.name(), type, stops, path),
                LocalTime.parse(origin.departure()), railwayKm);
    }

    Journey journey(Live live) {
        Instant start = live.startDate().atTime(originDeparture).atZone(INDIA).toInstant();
        CurrentLocation location = live.currentLocation();
        // Anything RailRadar doesn't call live is its own estimate, so it must not be shown as a report.
        boolean reported = live.isLive() && live.lastUpdatedAt() != null
                && location != null && location.distanceFromOriginKm() != null;
        return new Journey(withLatestPlatforms(live), start, reported ? observation(live, start) : null);
    }

    /** The live answer can carry a newer platform than the timetable. */
    private Train withLatestPlatforms(Live live) {
        if (live.route() == null) {
            return train;
        }
        Map<String, String> platforms = new HashMap<>();
        live.route().stream()
                .filter(stop -> stop.platform() != null && !stop.platform().isBlank())
                .forEach(stop -> platforms.put(stop.stationCode(), stop.platform()));
        List<Stop> stops = train.stops().stream()
                .map(stop -> stop.withPlatform(platforms.getOrDefault(stop.code(), stop.platform())))
                .toList();
        return new Train(train.number(), train.name(), train.type(), stops, train.path());
    }

    private Observation observation(Live live, Instant start) {
        CurrentLocation location = live.currentLocation();
        double km = toLineKm(location.distanceFromOriginKm());
        Instant observedAt = live.lastUpdatedAt().toInstant();
        if (km >= train.destination().km() && location.delayMinutes() != null) {
            Instant arrivedAt = start.plus(train.destination().arrival())
                    .plusSeconds(Math.round(location.delayMinutes() * 60));
            observedAt = arrivedAt.isBefore(observedAt) ? arrivedAt : observedAt;
        }
        return new Observation(km, observedAt);
    }

    /** Converts a railway distance to a distance along the drawn line. */
    double toLineKm(double railway) {
        List<Stop> stops = train.stops();
        if (railway <= railwayKm.getFirst()) {
            return stops.getFirst().km();
        }
        for (int i = 1; i < stops.size(); i++) {
            if (railway <= railwayKm.get(i)) {
                double fraction = (railway - railwayKm.get(i - 1)) / (railwayKm.get(i) - railwayKm.get(i - 1));
                return stops.get(i - 1).km() + fraction * (stops.get(i).km() - stops.get(i - 1).km());
            }
        }
        return stops.getLast().km();
    }

    private static boolean isUsable(RouteStop stop) {
        boolean hasTime = stop.arrival() != null && stop.arrivalDay() != null
                || stop.departure() != null && stop.departureDay() != null;
        return stop.isHalt() && hasTime && stop.station().lat() != null && stop.station().lng() != null;
    }

    private static List<GeoPoint> path(RailRadarApi.RouteLine route, List<RouteStop> halts) {
        if (route != null && route.geojson() != null && route.geojson().geometry() != null
                && route.geojson().geometry().coordinates() != null
                && route.geojson().geometry().coordinates().size() >= 2) {
            return route.geojson().geometry().coordinates().stream()
                    .map(point -> new GeoPoint(point.get(1), point.get(0)))
                    .toList();
        }
        // No track line available: straight lines between stations are better than no map.
        return halts.stream().map(halt -> new GeoPoint(halt.station().lat(), halt.station().lng())).toList();
    }

    private static Duration sinceMidnight(String time, int day) {
        return Duration.ofDays(day - 1L).plusSeconds(LocalTime.parse(time).toSecondOfDay());
    }
}
