package com.traintracker.alerts;

import java.util.List;
import java.util.UUID;

public interface AlertRepository {

    void insert(Alert alert);

    /** Newest first. */
    List<Alert> findByTrip(UUID tripId);
}
