package com.traintracker.explore;

import com.traintracker.domain.TrainType;
import com.traintracker.domain.TravelClass;
import com.traintracker.fares.FareEstimator;
import com.traintracker.simulation.SimulatedTrainDataProvider;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExploreServiceTest {

    private final SimulatedTrainDataProvider provider =
            new SimulatedTrainDataProvider(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC), 1);
    private final ExploreService explore = new ExploreService(provider, new FareEstimator());

    @Test
    void countsWhatIsRunningAndWhatExists() {
        var overview = explore.overview();

        assertEquals(provider.allTrains().size(), overview.total());
        assertEquals(provider.runningTrains().size(), overview.running());
        assertTrue(overview.types().stream().allMatch(count -> count.running() <= count.total()));
    }

    @Test
    void pagesThroughEveryTrainOnce() {
        int total = explore.directory(Set.of(), false, 0).total();
        int listed = 0;
        for (int page = 0; !explore.directory(Set.of(), false, page).trains().isEmpty(); page++) {
            listed += explore.directory(Set.of(), false, page).trains().size();
        }
        assertEquals(total, listed);
    }

    @Test
    void filtersByKindAndByRunningNow() {
        var page = explore.directory(Set.of(TrainType.MEMU), true, 0);

        assertTrue(page.total() > 0);
        assertTrue(page.trains().stream().allMatch(e -> e.train().type() == TrainType.MEMU && e.running() != null));
    }

    @Test
    void pricesOnlyJourneysTheTrainMakes() {
        assertEquals(TravelClass.CC, explore.fares("00001", "SC", "BZA").orElseThrow().getFirst().travelClass());
        assertTrue(explore.fares("00001", "BZA", "SC").isEmpty());
        assertTrue(explore.fares("00001", "SC", "NDLS").isEmpty());
        assertTrue(explore.exactFare("00001", "SC", "BZA", TravelClass.CC).isEmpty());
    }
}
