package com.traintracker;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("tracker")
public record TrackerProperties(Duration pushInterval, Source source, Simulation simulation, RailRadar railradar, Push push) {

    public enum Source {
        DEMO, RAILRADAR
    }

    /** @param contact website or mailto address where a push service can reach whoever runs the app */
    public record Push(String contact) {
    }

    public record Simulation(double clockRate) {
    }

    public record RailRadar(String baseUrl, String apiKey, Duration mapRefreshEvery, TrainRefresh trainRefresh) {

        /** Records print every field by default, which would put the key in logs. */
        @Override
        public String toString() {
            return "RailRadar[baseUrl=" + baseUrl + ", mapRefreshEvery=" + mapRefreshEvery
                    + ", trainRefresh=" + trainRefresh + "]";
        }
    }

    /** How often to ask for a watched train, by how soon it reaches a station. */
    public record TrainRefresh(Duration nearStation, Duration normal, Duration farFromStation) {
    }
}
