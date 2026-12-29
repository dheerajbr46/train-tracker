package com.traintracker.stations;

import com.traintracker.domain.BoardEntry;
import com.traintracker.fares.FareEstimator;
import com.traintracker.simulation.SimulatedTrainDataProvider;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationServiceTest {

    private final Instant now = Instant.parse("2026-01-01T06:00:00Z");
    private final StationService stations =
            new StationService(new SimulatedTrainDataProvider(Clock.fixed(now, ZoneOffset.UTC), 1), new FareEstimator());

    @Test
    void findsStationsByNameOrCode() {
        assertEquals("WL", stations.search("waran").getFirst().code());
        assertEquals("BZA", stations.search("bza").getFirst().code());
        assertEquals(1, stations.search("New Delhi").size());
        assertEquals(List.of(), stations.search("w"));
    }

    @Test
    void showsWhatIsComingSoonestFirst() {
        List<BoardEntry> board = stations.board("NGP");

        assertTrue(board.size() > 3, "only " + board.size());
        for (int i = 1; i < board.size(); i++) {
            assertTrue(!board.get(i).expected().isBefore(board.get(i - 1).expected()));
        }
        assertTrue(board.stream().filter(entry -> entry.expectedDeparture() == null)
                .allMatch(entry -> entry.expectedArrival().isAfter(now.minusSeconds(15 * 60))));
        assertTrue(board.stream().filter(entry -> entry.status() == BoardEntry.Status.DEPARTED)
                .allMatch(entry -> entry.expectedDeparture().isAfter(now.minusSeconds(15 * 60))));
        assertTrue(board.stream().filter(entry -> entry.status() == BoardEntry.Status.EXPECTED)
                .allMatch(entry -> entry.expected().isAfter(now)));
    }

    @Test
    void offersOnlyTrainsThatCanStillBeCaught() {
        var options = stations.trainsBetween("NDLS", "BPL", now);

        assertTrue(!options.isEmpty());
        assertTrue(options.stream().allMatch(option -> option.connection().departure()
                .plus(option.connection().delay() == null ? java.time.Duration.ZERO : option.connection().delay()).isAfter(now)));
        assertTrue(options.stream().allMatch(option -> option.connection().arrival().isAfter(option.connection().departure())));
        assertEquals(List.of(), stations.trainsBetween("NDLS", "NDLS", now));
        Instant tomorrow = now.plusSeconds(24 * 3600);
        assertTrue(stations.trainsBetween("NDLS", "BPL", tomorrow).stream().allMatch(option ->
                option.connection().departure().isAfter(tomorrow.minusSeconds(3 * 3600))));
    }
}
