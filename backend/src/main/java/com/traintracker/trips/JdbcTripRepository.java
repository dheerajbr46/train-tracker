package com.traintracker.trips;

import com.traintracker.domain.TrainType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Repository
public class JdbcTripRepository implements TripRepository {

    private final JdbcClient jdbc;

    public JdbcTripRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Trip trip) {
        jdbc.sql("""
                        INSERT INTO trips (id, owner_hash, source, train_number, train_name, train_type, run_start,
                            boarding_code, boarding_name, destination_code, destination_name, distance_km, stage,
                            scheduled_departure, scheduled_arrival, expected_departure, expected_arrival)
                        VALUES (:id, :owner, :source, :number, :name, :type, :runStart,
                            :boardingCode, :boardingName, :destinationCode, :destinationName, :distance, :stage,
                            :scheduledDeparture, :scheduledArrival, :expectedDeparture, :expectedArrival)
                        """)
                .param("id", trip.id())
                .param("owner", trip.ownerHash())
                .param("source", trip.source())
                .param("number", trip.trainNumber())
                .param("name", trip.trainName())
                .param("type", trip.trainType().name())
                .param("runStart", toDatabase(trip.runStart()))
                .param("boardingCode", trip.boarding().code())
                .param("boardingName", trip.boarding().name())
                .param("destinationCode", trip.destination().code())
                .param("destinationName", trip.destination().name())
                .param("distance", trip.distanceKm())
                .param("stage", trip.stage().name())
                .param("scheduledDeparture", toDatabase(trip.scheduledDeparture()))
                .param("scheduledArrival", toDatabase(trip.scheduledArrival()))
                .param("expectedDeparture", toDatabase(trip.expectedDeparture()))
                .param("expectedArrival", toDatabase(trip.expectedArrival()))
                .update();
    }

    @Override
    public void updateProgress(Trip trip) {
        jdbc.sql("""
                        UPDATE trips SET stage = :stage,
                            expected_departure = :expectedDeparture, expected_arrival = :expectedArrival,
                            actual_departure = :actualDeparture, actual_arrival = :actualArrival
                        WHERE id = :id
                        """)
                .param("stage", trip.stage().name())
                .param("expectedDeparture", toDatabase(trip.expectedDeparture()))
                .param("expectedArrival", toDatabase(trip.expectedArrival()))
                .param("actualDeparture", toDatabase(trip.actualDeparture()), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("actualArrival", toDatabase(trip.actualArrival()), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("id", trip.id())
                .update();
    }

    @Override
    public List<Trip> findByOwner(String ownerHash, String source) {
        return jdbc.sql("SELECT * FROM trips WHERE owner_hash = :owner AND source = :source ORDER BY scheduled_departure")
                .param("owner", ownerHash)
                .param("source", source)
                .query(JdbcTripRepository::read)
                .list();
    }

    @Override
    public List<Trip> findUnfinished(String source) {
        return jdbc.sql("SELECT * FROM trips WHERE source = :source AND stage <> 'COMPLETED' ORDER BY scheduled_departure")
                .param("source", source)
                .query(JdbcTripRepository::read)
                .list();
    }

    @Override
    public boolean delete(UUID id, String ownerHash) {
        return jdbc.sql("DELETE FROM trips WHERE id = :id AND owner_hash = :owner")
                .param("id", id)
                .param("owner", ownerHash)
                .update() > 0;
    }

    private static Trip read(ResultSet row, int rowNumber) throws SQLException {
        return new Trip(row.getObject("id", UUID.class), row.getString("owner_hash"), row.getString("source"),
                row.getString("train_number"), row.getString("train_name"),
                TrainType.valueOf(row.getString("train_type")), instant(row, "run_start"),
                new Trip.Place(row.getString("boarding_code"), row.getString("boarding_name")),
                new Trip.Place(row.getString("destination_code"), row.getString("destination_name")),
                row.getDouble("distance_km"), TripStage.valueOf(row.getString("stage")),
                instant(row, "scheduled_departure"), instant(row, "scheduled_arrival"),
                instant(row, "expected_departure"), instant(row, "expected_arrival"),
                instant(row, "actual_departure"), instant(row, "actual_arrival"));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime toDatabase(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
