package com.traintracker.alerts;

/** Gets an alert onto somebody's phone. Must not hold up the caller. */
public interface Notifier {

    void send(String ownerHash, Alert alert);
}
