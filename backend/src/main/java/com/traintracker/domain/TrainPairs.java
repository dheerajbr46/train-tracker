package com.traintracker.domain;

import java.util.Optional;

/**
 * Indian trains usually run in pairs, one each way, with an odd number followed by an even one: 12723 and
 * 12724. This is a convention, not a rule, so the stations have to be checked too.
 */
public final class TrainPairs {

    private TrainPairs() {
    }

    public static Optional<String> partnerOf(String number) {
        if (!number.matches("\\d{5}")) {
            return Optional.empty();
        }
        int value = Integer.parseInt(number);
        return Optional.of("%05d".formatted(value % 2 == 1 ? value + 1 : value - 1));
    }
}
