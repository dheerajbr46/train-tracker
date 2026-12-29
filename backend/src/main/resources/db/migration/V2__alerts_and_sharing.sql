-- The last platform the traveller was told about, so a change can be noticed.
ALTER TABLE trips ADD COLUMN announced_platform VARCHAR(20);
-- How long before the train to say it's time to set off. Null means not at all.
ALTER TABLE trips ADD COLUMN leave_minutes INTEGER;
-- Set while a trip is shared. The link itself isn't stored.
ALTER TABLE trips ADD COLUMN share_hash VARCHAR(64);
CREATE INDEX trips_by_share ON trips (share_hash);

CREATE TABLE trip_alerts (
    trip_id   UUID                     NOT NULL REFERENCES trips (id) ON DELETE CASCADE,
    -- Names what the alert is about, so nobody is told the same thing twice.
    alert_key VARCHAR(60)              NOT NULL,
    kind      VARCHAR(30)              NOT NULL,
    title     VARCHAR(200)             NOT NULL,
    body      VARCHAR(500)             NOT NULL,
    raised_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (trip_id, alert_key)
);

-- Browsers that want alerts on their lock screen.
CREATE TABLE push_subscriptions (
    -- Hash of the address, which can be too long to be a key itself.
    id         VARCHAR(64)   PRIMARY KEY,
    owner_hash VARCHAR(64)   NOT NULL,
    endpoint   VARCHAR(2000) NOT NULL,
    public_key VARCHAR(200)  NOT NULL,
    auth       VARCHAR(100)  NOT NULL
);
CREATE INDEX push_by_owner ON push_subscriptions (owner_hash);

-- Identifies this server to the push services. Made on first use, so there is nothing to set up.
CREATE TABLE push_identity (
    id          INTEGER      PRIMARY KEY,
    public_key  VARCHAR(200) NOT NULL,
    private_key VARCHAR(200) NOT NULL
);
