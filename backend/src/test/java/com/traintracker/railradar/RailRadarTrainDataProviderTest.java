package com.traintracker.railradar;

import com.traintracker.domain.Journey;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Stop;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainType;
import com.traintracker.tracking.DataSourceException;
import com.traintracker.tracking.RefreshPolicy;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RailRadarTrainDataProviderTest {

    private final FakeApi api = new FakeApi();
    private final ManualClock clock = new ManualClock();
    private final RailRadarTrainDataProvider provider =
            new RailRadarTrainDataProvider(api, Duration.ofMinutes(5),
                    new RefreshPolicy(Duration.ofMinutes(2), Duration.ofMinutes(5), Duration.ofMinutes(10)),
                    clock, Runnable::run);

    @Test
    void searchUsesOneRequestHoweverMuchIsTyped() {
        assertEquals("12001", provider.search("1", 10).getFirst().number());
        assertEquals(1, provider.search("night", 10).size());
        assertEquals(1, api.calls);
    }

    @Test
    void unknownNumbersCostNothingExtra() {
        assertTrue(provider.findTrain("99999").isEmpty());
        assertEquals(1, api.calls);
    }

    @Test
    void placesStopsOnTheTrackLineAndHandlesMidnight() {
        Train train = provider.findTrain("12001").orElseThrow();

        assertEquals(TrainType.SUPERFAST, train.type());
        assertEquals(3, train.stops().size());
        assertEquals(111.2, train.stops().get(1).km(), 0.5);
        assertEquals(Duration.ofMinutes(120), train.stops().get(1).arrival());
        assertEquals(Duration.ofMinutes(240), train.destination().arrival());
    }

    @Test
    void convertsRailwayDistanceToTheTrackLine() {
        provider.findTrain("12001");
        Journey journey = provider.currentJourney("12001").orElseThrow();

        assertEquals(Instant.parse("2026-01-01T17:30:00Z"), journey.scheduledStart());
        // 60 of 120 railway km is half way to the middle stop, wherever that is on the line.
        assertEquals(55.6, journey.latest().km(), 0.5);
    }

    @Test
    void neverPresentsTheSourcesOwnEstimateAsAReport() {
        api.isLive = false;
        provider.findTrain("12001");
        assertEquals(null, provider.currentJourney("12001").orElseThrow().latest());
    }

    @Test
    void timesAnArrivalByItsDelayRatherThanTheLatestUpdate() {
        api.railwayKm = 240;
        api.updatedAt = OffsetDateTime.parse("2026-01-02T05:00:00+05:30");
        provider.findTrain("12001");

        // Due at 03:00 and 10 minutes late, however long ago that was.
        assertEquals(Instant.parse("2026-01-01T21:40:00Z"),
                provider.currentJourney("12001").orElseThrow().latest().observedAt());
    }

    @Test
    void prefersTheLivePlatformOverTheTimetable() {
        provider.findTrain("12001");
        List<Stop> stops = provider.currentJourney("12001").orElseThrow().train().stops();

        assertEquals("4", stops.get(1).platform());
        assertEquals("1", stops.get(2).platform());
    }

    @Test
    void mapsAllTrainsWithOneRequestAndKeepsThemMoving() {
        assertEquals(20.0, provider.runningTrains().getFirst().location().lat(), 0.001);
        clock.now = clock.now.plus(Duration.ofMinutes(4));
        MapTrain train = provider.runningTrains().getFirst();

        assertEquals(20.4, train.location().lat(), 0.001);
        assertEquals(0, train.heading(), 0.001);
        assertEquals(TrainType.RAJDHANI, train.type());
        assertEquals(1, api.calls);
    }

    @Test
    void doesNotHammerAFailingMapFeed() {
        api.failLive = true;
        for (int i = 0; i < 10; i++) {
            assertThrows(DataSourceException.class, provider::runningTrains);
        }
        assertEquals(1, api.calls);
    }

    @Test
    void listsRunsOnlyOnTheDaysTheTrainRuns() {
        // 1 January 2026 is a Thursday, and the train leaves at 23:00 in India.
        assertEquals(List.of(Instant.parse("2026-01-01T17:30:00Z"), Instant.parse("2026-01-03T17:30:00Z")),
                provider.runs("12001", Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-07T00:00:00Z")));
    }

    @Test
    void asksForTheRightDayAndSharesTheRunInProgress() {
        provider.journey("12001", Instant.parse("2026-01-03T17:30:00Z"));
        assertEquals(LocalDate.of(2026, 1, 3), api.askedFor);

        provider.currentJourney("12001");
        int calls = api.calls;
        provider.journey("12001", Instant.parse("2026-01-01T17:30:00Z"));
        assertEquals(calls, api.calls);
    }

    @Test
    void keepsOnlyTimesThatWereReallySeen() {
        provider.findTrain("12001");
        var actual = provider.currentJourney("12001").orElseThrow().actual();

        assertEquals(Instant.parse("2026-01-01T19:47:00Z"), actual.get("B").departure());
        assertEquals(null, actual.get("C"));
    }

    @Test
    void refreshesOnlyWhenDue() {
        provider.findTrain("12001");
        for (int i = 0; i < 100; i++) {
            provider.currentJourney("12001");
        }
        assertEquals(4, api.calls); // names, details, route, live
        clock.now = clock.now.plus(Duration.ofMinutes(9)); // An hour from the next station, so no hurry.
        provider.currentJourney("12001");
        assertEquals(4, api.calls);
        clock.now = clock.now.plus(Duration.ofMinutes(10));
        provider.currentJourney("12001");
        assertEquals(5, api.calls);
    }

    @Test
    void keepsTheLastReportWhenTheSourceFails() {
        provider.findTrain("12001");
        Journey before = provider.currentJourney("12001").orElseThrow();
        api.failLive = true;
        clock.now = clock.now.plus(Duration.ofMinutes(10));
        provider.currentJourney("12001");
        provider.currentJourney("12001");

        assertEquals(before, provider.currentJourney("12001").orElseThrow());
        assertEquals(5, api.calls); // one failed attempt, not one per call
    }

    private static final class FakeApi implements RailRadarApi {
        int calls;
        LocalDate askedFor;
        boolean isLive = true;
        double railwayKm = 60;
        OffsetDateTime updatedAt = OffsetDateTime.parse("2026-01-02T00:00:00+05:30");
        boolean failLive;

        @Override
        public Map<String, String> trainNames() {
            calls++;
            return Map.of("12001", "Night Express", "12002", "Day Express");
        }

        @Override
        public Details details(String number) {
            calls++;
            return new Details(new TrainInfo(number, "Night Express", "Superfast Express", List.of("thu", "sat")), List.of(
                    new RouteStop(new Station("A", "A", 0.0, 0.0), true, null, null, "23:00", 1, 0, "1"),
                    new RouteStop(new Station("X", "Pass-through", 0.0, 0.5), false, "23:50", 1, "23:50", 1, 55, "1"),
                    new RouteStop(new Station("B", "B", 0.0, 1.0), true, "01:00", 2, "01:05", 2, 120, "1"),
                    new RouteStop(new Station("C", "C", 0.0, 2.0), true, "03:00", 2, null, null, 240, "1")));
        }

        @Override
        public RouteLine route(String number) {
            calls++;
            return new RouteLine(new GeoJson(new Geometry(List.of(List.of(0.0, 0.0), List.of(2.0, 0.0)))));
        }

        @Override
        public List<MapItem> runningTrains() {
            calls++;
            if (failLive) {
                throw new DataSourceException("feed withdrawn", null);
            }
            return List.of(new MapItem("12951", "Rajdhani", "Rajdhani", 60.0, 20.0, 78.0, 60.0, "Next", 21.0, 78.0, 70.0));
        }

        @Override
        public Live live(String number, LocalDate date) {
            calls++;
            askedFor = date;
            if (failLive) {
                throw new DataSourceException("quota used up", null);
            }
            return new Live(LocalDate.of(2026, 1, 1), updatedAt, isLive,
                    new CurrentLocation(railwayKm, 10.0),
                    List.of(new LiveStop("B", "4", null, OffsetDateTime.parse("2026-01-02T01:17:00+05:30"), "observed"),
                            new LiveStop("C", null, OffsetDateTime.parse("2026-01-02T03:09:00+05:30"), null, "estimated")));
        }
    }

    private static final class ManualClock extends Clock {
        Instant now = Instant.parse("2026-01-01T18:31:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
