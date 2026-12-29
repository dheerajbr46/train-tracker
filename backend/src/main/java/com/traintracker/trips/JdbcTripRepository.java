package com.traintracker.trips;

import com.traintracker.domain.TrainType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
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
                            scheduled_departure, scheduled_arrival, expected_departure, expected_arrival, leave_minutes)
                        VALUES (:id, :owner, :source, :number, :name, :type, :runStart,
                            :boardingCode, :boardingName, :destinationCode, :destinationName, :distance, :stage,
                            :scheduledDeparture, :scheduledArrival, :expectedDeparture, :expectedArrival, :leaveMinutes)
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
                .param("leaveMinutes", trip.leaveMinutes(), Types.INTEGER)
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
                .param("actualDeparture", toDatabase(trip.actualDeparture()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("actualArrival", toDatabase(trip.actualArrival()), Types.TIMESTAMP_WITH_TIMEZONE)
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
        return jdbc.sql("SELECT * FROM trips WHERE source = :source AND stage NOT IN ('COMPLETED', 'CANCELLED') ORDER BY scheduled_departure")
                .param("source", source)
                .query(JdbcTripRepository::read)
                .list();
    }

    @Override
    public void updateAnnouncedPlatform(UUID id, String platform) {
        jdbc.sql("UPDATE trips SET announced_platform = :platform WHERE id = :id")
                .param("platform", platform)
                .param("id", id)
                .update();
    }

    @Override
    public boolean updateLeaveMinutes(UUID id, String ownerHash, Integer minutes) {
        return jdbc.sql("UPDATE trips SET leave_minutes = :minutes WHERE id = :id AND owner_hash = :owner")
                .param("minutes", minutes, Types.INTEGER)
                .param("id", id)
                .param("owner", ownerHash)
                .update() > 0;
    }

    @Override
    public boolean updateShare(UUID id, String ownerHash, String shareHash) {
        return jdbc.sql("UPDATE trips SET share_hash = :share WHERE id = :id AND owner_hash = :owner")
                .param("share", shareHash, Types.VARCHAR)
                .param("id", id)
                .param("owner", ownerHash)
                .update() > 0;
    }

    @Override
    public Optional<Trip> findByShare(String shareHash, String source) {
        return jdbc.sql("SELECT * FROM trips WHERE share_hash = :share AND source = :source")
                .param("share", shareHash)
                .param("source", source)
                .query(JdbcTripRepository::read)
                .optional();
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
                instant(row, "actual_departure"), instant(row, "actual_arrival"),
                row.getString("announced_platform"), row.getObject("leave_minutes", Integer.class),
                row.getString("share_hash"));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime toDatabase(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
