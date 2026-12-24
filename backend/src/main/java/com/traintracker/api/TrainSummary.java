package com.traintracker.api;

import com.traintracker.domain.TrainListing;
import com.traintracker.domain.TrainType;

public record TrainSummary(String number, String name, TrainType type, String from, String to) {

    public static TrainSummary of(TrainListing listing) {
        return new TrainSummary(listing.number(), listing.name(), listing.type(), listing.from(), listing.to());
    }
}
