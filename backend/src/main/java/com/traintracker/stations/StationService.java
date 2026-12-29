package com.traintracker.stations;

import com.traintracker.domain.BoardEntry;
import com.traintracker.domain.Connection;
import com.traintracker.domain.Station;
import com.traintracker.fares.FareEstimator;
import com.traintracker.tracking.TrainDataProvider;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/** What's happening at a station, and which trains go from one to another. */
public class StationService {

    private static final int MAX_RESULTS = 8;
    /** Trains that left a moment ago are still useful to somebody running for one. */
    private static final Duration KEEP_DEPARTED = Duration.ofMinutes(15);
    private static final Duration EARLIER_IS_FINE = Duration.ofHours(3);
    private static final Duration LOOK_AHEAD = Duration.ofHours(24);

    private final TrainDataProvider provider;
    private final FareEstimator fares;

    public StationService(TrainDataProvider provider, FareEstimator fares) {
        this.provider = provider;
        this.fares = fares;
    }

    /** @param cheapest typical price of the cheapest ticket */
    public record Option(Connection connection, OptionalInt cheapest) {
    }

    public List<Station> search(String query) {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        if (needle.length() < 2) {
            return List.of();
        }
        return provider.stations().stream()
                .filter(station -> station.code().toLowerCase(Locale.ROOT).equals(needle)
                        || station.name().toLowerCase(Locale.ROOT).contains(needle))
                .sorted(Comparator
                        .comparing((Station station) -> !station.code().toLowerCase(Locale.ROOT).equals(needle))
                        .thenComparing(station -> !station.name().toLowerCase(Locale.ROOT).startsWith(needle))
                        .thenComparing(Station::name))
                .limit(MAX_RESULTS)
                .toList();
    }

    public Optional<Station> find(String code) {
        return provider.stations().stream().filter(station -> station.code().equals(code)).findFirst();
    }

    /** Soonest first. */
    public List<BoardEntry> board(String code) {
        Instant oldest = now().minus(KEEP_DEPARTED);
        return provider.stationBoard(code).stream()
                .filter(entry -> entry.expected() != null)
                .filter(entry -> entry.status() != BoardEntry.Status.DEPARTED
                        || entry.expectedDeparture() != null && entry.expectedDeparture().isAfter(oldest))
                .filter(entry -> entry.expectedDeparture() != null || entry.expectedArrival().isAfter(oldest))
                .sorted(Comparator.comparing(BoardEntry::expected))
                .toList();
    }

    /**
     * Trains that can still be caught, soonest arrival first. Those that are cancelled are left out.
     *
     * @param around when the traveller wanted to leave. Trains from a few hours before that are offered too.
     */
    public List<Option> trainsBetween(String from, String to, Instant around) {
        Instant now = now();
        Instant earliest = around.minus(EARLIER_IS_FINE);
        Instant after = earliest.isAfter(now) ? earliest : now;
        return provider.trainsBetween(from, to, after).stream()
                .filter(train -> !train.cancelled())
                .filter(train -> leaves(train).isAfter(after) && train.departure().isBefore(after.plus(LOOK_AHEAD)))
                .sorted(Comparator.comparing((Connection train) -> train.arrival().plus(delay(train))))
                .map(train -> new Option(train, fares.cheapest(train.type(), train.km())))
                .toList();
    }

    private static Instant leaves(Connection train) {
        return train.departure().plus(delay(train));
    }

    private static Duration delay(Connection train) {
        return train.delay() == null ? Duration.ZERO : train.delay();
    }

    public Instant now() {
        return provider.clock().instant();
    }
}
