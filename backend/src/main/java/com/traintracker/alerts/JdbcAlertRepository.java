package com.traintracker.alerts;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Repository
public class JdbcAlertRepository implements AlertRepository {

    private final JdbcClient jdbc;

    public JdbcAlertRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Alert alert) {
        jdbc.sql("""
                        INSERT INTO trip_alerts (trip_id, alert_key, kind, title, body, raised_at)
                        VALUES (:trip, :key, :kind, :title, :body, :raisedAt)
                        """)
                .param("trip", alert.tripId())
                .param("key", alert.key())
                .param("kind", alert.kind().name())
                .param("title", alert.title())
                .param("body", alert.body())
                .param("raisedAt", alert.raisedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<Alert> findByTrip(UUID tripId) {
        return jdbc.sql("SELECT * FROM trip_alerts WHERE trip_id = :trip ORDER BY raised_at DESC")
                .param("trip", tripId)
                .query((row, number) -> new Alert(tripId, row.getString("alert_key"),
                        Alert.Kind.valueOf(row.getString("kind")), row.getString("title"), row.getString("body"),
                        row.getObject("raised_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
