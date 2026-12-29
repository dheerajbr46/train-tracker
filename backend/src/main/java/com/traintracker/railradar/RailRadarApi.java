package com.traintracker.railradar;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** The parts of the RailRadar API this app uses. See https://railradar.in/docs. Each call uses quota. */
public interface RailRadarApi {

    /** Every train, in one request. */
    List<DirectoryItem> directory();

    /** Every train number and its name. */
    Map<String, String> trainNames();

    Details details(String number);

    RouteLine route(String number);

    /** @param date the day the run left its first station, or null for the one in progress */
    Live live(String number, LocalDate date);

    /** Every train running now, in one request. */
    List<MapItem> runningTrains();

    /** Every cancelled or changed run around today, in one request. */
    Exceptions exceptions();

    /** Every station code and its name. */
    Map<String, String> stations();

    Board board(String station);

    /** Trains that are at the first station on this day, with their live status there. */
    Between between(String from, String to, LocalDate date);

    DelayReport delays(String number);

    record Board(List<BoardItem> trains) {
    }

    record BoardItem(BoardTrain train, BoardStop stop, BoardLive live) {
    }

    record BoardTrain(String number, String name, String type) {
    }

    /** Times are "HH:mm" in Indian time, missing where the train starts or ends. */
    record BoardStop(String arrival, String departure, String platform) {
    }

    record BoardLive(String type, OffsetDateTime expectedArrivalTime, OffsetDateTime expectedDepartureTime,
                     OffsetDateTime departedAt, Integer delayMinutes) {
    }

    record Between(List<BetweenItem> trains) {
    }

    /** @param duration in minutes */
    record BetweenItem(BoardTrain train, BetweenStop from, double distance, double duration, BoardLive live) {
    }

    record BetweenStop(String departure) {
    }

    record DelayReport(DelaySummary summary, List<StationDelay> route) {
    }

    record DelaySummary(Double punctualityPercentage) {
    }

    record StationDelay(String stationCode, String stationName, Integer arrivalDelayMinutes,
                        Integer departureDelayMinutes) {
    }

    Fare fare(String number, String from, String to, String classCode, LocalDate date);

    record DirectoryItem(
            @JsonProperty("train_number") String number,
            @JsonProperty("train_name") String name,
            @JsonProperty("train_type") String type,
            @JsonProperty("source_station_name") String from,
            @JsonProperty("destination_station_name") String to,
            @JsonProperty("distance_km") Double km,
            @JsonProperty("travel_time_minutes") Double minutes) {
    }

    record Exceptions(List<ExceptionItem> trains) {
    }

    record ExceptionItem(String trainNumber, String trainName, String trainType, LocalDate startDate,
                         String sourceStationName, String destinationStationName, String primaryType, String message) {
    }

    record Fare(FareBreakdown breakdown) {
    }

    record FareBreakdown(Double totalFare) {
    }

    record Details(TrainInfo train, List<RouteStop> route) {
    }

    /** @param runDays the days it leaves its first station, such as "mon" */
    record TrainInfo(String number, String name, String type, List<String> runDays) {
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

    /** @param provenance "observed" if the actual times were really seen */
    record LiveStop(String stationCode, String platform, OffsetDateTime actualArrival,
                    OffsetDateTime actualDeparture, String provenance) {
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
