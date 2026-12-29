package com.traintracker.railradar;

import com.traintracker.domain.BoardEntry;
import com.traintracker.domain.Connection;
import com.traintracker.domain.Disruption;
import com.traintracker.domain.Journey;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Stop;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainType;
import com.traintracker.domain.TravelClass;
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
import java.util.Optional;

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
    void listsEveryTrainWithOneRequest() {
        var train = provider.allTrains().stream().filter(t -> t.number().equals("12001")).findFirst().orElseThrow();

        assertEquals("Start", train.from());
        assertEquals(240.0, train.km());
        assertEquals(Integer.valueOf(240), train.minutes());
        assertEquals(TrainType.SUPERFAST, train.type()); // From the number, not the broad "Mail/Express".
        assertEquals("12001", provider.search("start", 10).getFirst().number());
        assertEquals(1, api.calls);
    }

    @Test
    void fallsBackToNamesAloneAndKeepsWorking() {
        api.failDirectory = true;
        assertEquals("12001", provider.search("night", 10).getFirst().number());
        assertTrue(provider.findTrain("12001").isPresent());
        provider.search("day", 10);
        assertEquals(4, api.calls); // directory, names, details, route
    }

    @Test
    void replaysOnlyWhatTheMapHasSeen() {
        assertTrue(provider.recentSnapshots().isEmpty());
        for (int i = 0; i < 5; i++) {
            provider.runningTrains();
            clock.now = clock.now.plus(Duration.ofMinutes(5));
        }
        var snapshots = provider.recentSnapshots();

        assertEquals(3, snapshots.size()); // 0, 10 and 20 minutes
        assertEquals("12951", snapshots.getFirst().trains().getFirst().number());
        clock.now = clock.now.plus(Duration.ofDays(2));
        provider.runningTrains();
        assertEquals(1, provider.recentSnapshots().size());
    }

    @Test
    void asksForDisruptionsRarely() {
        Disruption cancelled = provider.disruptions(Duration.ofMinutes(30)).getFirst();
        provider.disruptions(Duration.ofMinutes(30));

        assertEquals(Disruption.Kind.CANCELLED, cancelled.kind());
        assertEquals(LocalDate.of(2026, 1, 2), cancelled.startDate());
        assertEquals(1, api.calls);
        clock.now = clock.now.plus(Duration.ofMinutes(31));
        provider.disruptions(Duration.ofMinutes(30));
        assertEquals(2, api.calls);
    }

    @Test
    void acceptsOlderCancellationsWhileTheTripIsFarOff() {
        provider.disruptions(Duration.ofHours(2));
        clock.now = clock.now.plus(Duration.ofMinutes(90));
        provider.disruptions(Duration.ofHours(2));
        assertEquals(1, api.calls);
        provider.disruptions(Duration.ofMinutes(30));
        assertEquals(2, api.calls);
    }

    @Test
    void readsAStationBoard() {
        List<BoardEntry> board = provider.stationBoard("B");

        assertEquals(Instant.parse("2026-01-01T19:40:00Z"), board.getFirst().expectedArrival());
        assertEquals(Instant.parse("2026-01-01T19:30:00Z"), board.getFirst().scheduledArrival());
        assertEquals("Start", board.getFirst().from());
        assertEquals(BoardEntry.Status.CANCELLED, board.getLast().status());
        assertEquals(null, board.getLast().expectedArrival());
        assertEquals(null, board.getLast().platform());
        provider.stationBoard("B");
        assertEquals(2, api.calls); // The board, and the list of trains for where they go.
    }

    @Test
    void findsTrainsBetweenStationsTodayAndTomorrow() {
        List<Connection> trains = provider.trainsBetween("A", "C", clock.now);

        // The 23:00 has left by now, but might still be standing there.
        assertEquals(Instant.parse("2026-01-01T17:30:00Z"), trains.getFirst().departure().minus(Duration.ofDays(1)));
        assertEquals(Duration.ofMinutes(20), trains.getFirst().delay());
        assertEquals(Duration.ofHours(4), Duration.between(trains.getFirst().departure(), trains.getFirst().arrival()));
        assertEquals(2, api.calls);
    }

    @Test
    void knowsHowLateATrainUsuallyIs() {
        var delays = provider.usualDelays("12001").orElseThrow();
        provider.usualDelays("12001");

        assertEquals(17, delays.stations().getFirst().minutes());
        assertEquals(1, api.calls);
    }

    @Test
    void asksForEachFareOnce() {
        LocalDate date = LocalDate.of(2026, 1, 3);
        assertEquals(Optional.of(1447), provider.fare("12001", "A", "C", TravelClass.A3, date));
        provider.fare("12001", "A", "C", TravelClass.A3, date);
        assertEquals(1, api.calls);
        provider.fare("12001", "A", "C", TravelClass.SL, date);
        assertEquals(2, api.calls);
    }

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
        assertEquals(4, api.calls); // directory, details, route, live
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
        boolean failDirectory;

        @Override
        public List<DirectoryItem> directory() {
            calls++;
            if (failDirectory) {
                throw new DataSourceException("not on this plan", null);
            }
            return List.of(new DirectoryItem("12001", "Night Express", "Mail/Express", "Start", "End", 240.0, 240.0),
                    new DirectoryItem("12002", "Day Express", "Mail/Express", "End", "Other", null, null));
        }

        @Override
        public Exceptions exceptions() {
            calls++;
            return new Exceptions(List.of(new ExceptionItem("12001", "Night Express", "Mail/Express",
                    LocalDate.of(2026, 1, 2), "Start", "End", "CANCELLED", "Fog")));
        }

        @Override
        public Map<String, String> stations() {
            calls++;
            return Map.of("A", "Alpha", "B", "Beta");
        }

        @Override
        public Board board(String station) {
            calls++;
            BoardTrain train = new BoardTrain("12001", "Night Express", "Mail/Express");
            OffsetDateTime due = OffsetDateTime.parse("2026-01-02T01:10:00+05:30");
            return new Board(List.of(
                    new BoardItem(train, new BoardStop("01:00", "01:05", "2"),
                            new BoardLive("upcoming", due, due.plusMinutes(5), null, 10)),
                    new BoardItem(train, new BoardStop(null, "02:00", ""),
                            new BoardLive("cancelled", null, due.plusHours(1), null, null))));
        }

        @Override
        public Between between(String from, String to, LocalDate date) {
            calls++;
            return new Between(List.of(new BetweenItem(new BoardTrain("12001", "Night Express", "Mail/Express"),
                    new BetweenStop("23:00"), 240, 240, new BoardLive("upcoming", null, null, null, 20))));
        }

        @Override
        public DelayReport delays(String number) {
            calls++;
            return new DelayReport(new DelaySummary(40.0), List.of(new StationDelay("B", "Beta", 17, 20)));
        }

        @Override
        public Fare fare(String number, String from, String to, String classCode, LocalDate date) {
            calls++;
            return new Fare(new FareBreakdown(1447.0));
        }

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
