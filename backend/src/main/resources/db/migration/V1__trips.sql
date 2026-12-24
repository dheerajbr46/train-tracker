CREATE TABLE trips (
    id                  UUID PRIMARY KEY,
    owner_hash          VARCHAR(64)              NOT NULL,
    -- Demo and real trips share the table but are never shown together.
    source              VARCHAR(20)              NOT NULL,
    train_number        VARCHAR(20)              NOT NULL,
    train_name          VARCHAR(200)             NOT NULL,
    train_type          VARCHAR(40)              NOT NULL,
    -- When this run of the train leaves its first station. Together with the number it identifies the run.
    run_start           TIMESTAMP WITH TIME ZONE NOT NULL,
    boarding_code       VARCHAR(10)              NOT NULL,
    boarding_name       VARCHAR(200)             NOT NULL,
    destination_code    VARCHAR(10)              NOT NULL,
    destination_name    VARCHAR(200)             NOT NULL,
    distance_km         DOUBLE PRECISION         NOT NULL,
    stage               VARCHAR(20)              NOT NULL,
    scheduled_departure TIMESTAMP WITH TIME ZONE NOT NULL,
    scheduled_arrival   TIMESTAMP WITH TIME ZONE NOT NULL,
    expected_departure  TIMESTAMP WITH TIME ZONE NOT NULL,
    expected_arrival    TIMESTAMP WITH TIME ZONE NOT NULL,
    -- Only ever set from a real report, never from an estimate.
    actual_departure    TIMESTAMP WITH TIME ZONE,
    actual_arrival      TIMESTAMP WITH TIME ZONE
);

CREATE INDEX trips_by_owner ON trips (owner_hash, source, scheduled_departure);
CREATE INDEX trips_by_stage ON trips (source, stage);
