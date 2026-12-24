package com.traintracker.domain;

/**
 * A search result.
 *
 * @param from name of the first station, or null if the source does not say
 * @param to   name of the last station, or null if the source does not say
 */
public record TrainListing(String number, String name, TrainType type, String from, String to) {
}
