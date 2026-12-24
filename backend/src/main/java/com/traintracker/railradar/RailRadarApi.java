package com.traintracker.railradar;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** The parts of the RailRadar API this app uses. See https://railradar.in/docs. Each call uses quota. */
public interface RailRadarApi {

    /** Every train number and its name. */
    Map<String, String> trainNames();

    Details details(String number);

    RouteLine route(String number);

    Live live(String number);

    /** Every train running now, in one request. */
    List<MapItem> runningTrains();

    record Details(TrainInfo train, List<RouteStop> route) {
    }

    record TrainInfo(String number, String name, String type) {
    }

    /** Times are "HH:mm" in Indian time; days count from 1. Arrival is missing at the origin. */
    record RouteStop(Station station, boolean isHalt, String arrival, Integer arrivalDay,
                     String departure, Integer departureDay, double distance, String platform) {
    }

    record Station(String code, String name, Double lat, Double lng) {
    }

    record RouteLine(GeoJson geojson) {
    }

    record GeoJson(Geometry geometry) {
    }

    /** Points are [longitude, latitude]. */
    record Geometry(List<List<Double>> coordinates) {
    }

    record Live(LocalDate startDate, OffsetDateTime lastUpdatedAt, boolean isLive, CurrentLocation currentLocation,
                List<LiveStop> route) {
    }

    record LiveStop(String stationCode, String platform) {
    }

    /**
     * One train from the all-trains feed. The minute fields count from the train's first departure.
     * RailRadar marks this feed "legacy", so it may be withdrawn.
     */
    record MapItem(
            @JsonProperty("train_number") String number,
            @JsonProperty("train_name") String name,
            @JsonProperty("type") String type,
            @JsonProperty("mins_since_dep") Double minutesSinceStart,
            @JsonProperty("current_lat") Double lastLat,
            @JsonProperty("current_lng") Double lastLng,
            @JsonProperty("departure_minutes") Double lastDeparture,
            @JsonProperty("next_station_name") String nextName,
            @JsonProperty("next_lat") Double nextLat,
            @JsonProperty("next_lng") Double nextLng,
            @JsonProperty("next_arrival_minutes") Double nextArrival) {
    }

    record CurrentLocation(Double distanceFromOriginKm, Double delayMinutes) {
    }
}
