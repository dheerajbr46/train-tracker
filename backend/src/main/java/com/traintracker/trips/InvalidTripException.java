package com.traintracker.trips;

/** A trip that can't be saved. The message is shown to the user. */
public class InvalidTripException extends RuntimeException {

    public InvalidTripException(String message) {
        super(message);
    }
}
