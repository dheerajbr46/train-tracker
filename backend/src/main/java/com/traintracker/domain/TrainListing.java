package com.traintracker.domain;

/**
 * A train in the timetable. Everything after the type is null if the source does not say.
 *
 * @param from    name of the first station
 * @param to      name of the last station
 * @param km      length of the whole route
 * @param minutes scheduled time for the whole route
 */
public record TrainListing(String number, String name, TrainType type, String from, String to, Double km,
                           Integer minutes) {
}
