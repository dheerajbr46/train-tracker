package com.traintracker.api;

import com.traintracker.domain.BoardEntry;
import com.traintracker.domain.Connection;
import com.traintracker.domain.Station;
import com.traintracker.domain.TrainType;
import com.traintracker.stations.StationService;

import java.time.Instant;
import java.util.List;

/** How the station answers look as JSON. All times are epoch milliseconds. */
public final class StationViews {

    private StationViews() {
    }

    public record Board(Station station, long asOf, List<BoardTrain> trains) {
    }

    public record BoardTrain(String number, String name, TrainType type, String from, String to,
                             Long scheduledArrival, Long expectedArrival, Long scheduledDeparture,
                             Long expectedDeparture, String platform, BoardEntry.Status status) {

        public static BoardTrain of(BoardEntry entry) {
            return new BoardTrain(entry.number(), entry.name(), entry.type(), entry.from(), entry.to(),
                    millis(entry.scheduledArrival()), millis(entry.expectedArrival()),
                    millis(entry.scheduledDeparture()), millis(entry.expectedDeparture()), entry.platform(), entry.status());
        }
    }

    public record Options(long asOf, List<OptionView> trains) {
    }

    /** @param delayMs null if the train hasn't been heard from yet */
    public record OptionView(String number, String name, TrainType type, long departure, long arrival, double km,
                             Long delayMs, Integer fromRupees) {

        public static OptionView of(StationService.Option option) {
            Connection train = option.connection();
            return new OptionView(train.number(), train.name(), train.type(), train.departure().toEpochMilli(),
                    train.arrival().toEpochMilli(), train.km(), train.delay() == null ? null : train.delay().toMillis(),
                    option.cheapest().isPresent() ? option.cheapest().getAsInt() : null);
        }
    }

    private static Long millis(Instant instant) {
        return instant == null ? null : instant.toEpochMilli();
    }
}
