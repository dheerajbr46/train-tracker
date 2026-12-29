package com.traintracker.domain;

import java.util.List;

/**
 * How late a train has been on average.
 *
 * @param punctualPercent how often it was on time, or null if unknown
 */
public record UsualDelays(List<AtStation> stations, Double punctualPercent) {

    public record AtStation(String code, String name, int minutes) {
    }
}
