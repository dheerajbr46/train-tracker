package com.traintracker.railradar;

import com.traintracker.domain.BoardEntry;
import com.traintracker.domain.Connection;
import com.traintracker.domain.Disruption;
import com.traintracker.domain.GeoPoint;
import com.traintracker.domain.Journey;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Snapshot;
import com.traintracker.domain.Station;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainListing;
import com.traintracker.domain.TrainType;
import com.traintracker.domain.TravelClass;
import com.traintracker.domain.UsualDelays;
import com.traintracker.railradar.RailRadarApi.BetweenItem;
import com.traintracker.railradar.RailRadarApi.BoardItem;
import com.traintracker.railradar.RailRadarApi.BoardLive;
import com.traintracker.railradar.RailRadarApi.DirectoryItem;
import com.traintracker.railradar.RailRadarApi.ExceptionItem;
import com.traintracker.railradar.RailRadarApi.MapItem;
import com.traintracker.tracking.DataSourceException;
import com.traintracker.tracking.RefreshPolicy;
import com.traintracker.tracking.TrainDataProvider;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Real train data from RailRadar, spending as few requests as possible: one a day for the list of trains, two
 * the first time a train is opened, then one per refresh while somebody is watching it, as
 * {@link RefreshPolicy} decides. The map of all trains is one request per refresh while somebody has it open,
 * and the replay is made from those same answers. Cancellations and each fare are asked for only when wanted.
 */
public final class RailRadarTrainDataProvider implements TrainDataProvider {

    /** No train takes longer than this, so older runs can be forgotten. */
    private static final int KEEP_RUNS_DAYS = 5;
    private static final Duration TIMETABLE_LIFETIME = Duration.ofHours(24);

    private static final Duration BOARD_LIFETIME = Duration.ofMinutes(5);
    private static final Duration BETWEEN_LIFETIME = Duration.ofMinutes(15);
    private static final int MAX_BOARDS = 200;
    private static final int ENOUGH_TODAY = 3;
    private static final Duration REPLAY = Duration.ofHours(24);
    /** Often enough for smooth movement across the country, without filling the memory. */
    private static final Duration REPLAY_STEP = Duration.ofMinutes(10);

    private static final System.Logger log = System.getLogger(RailRadarTrainDataProvider.class.getName());

    /** Without this, every viewer would repeat a failing first request. */
    private static final Duration FIRST_LOAD_RETRY = Duration.ofSeconds(30);

    private final RailRadarApi api;
    private final Duration mapRefreshEvery;
    private final RefreshPolicy refreshPolicy;
    private final Clock clock;
    private final Executor executor;

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final Cached<Map<String, TrainListing>> directory = new Cached<>(TIMETABLE_LIFETIME, this::loadDirectory);
    private final Cached<List<Disruption>> disruptions = new Cached<>(TIMETABLE_LIFETIME, this::loadDisruptions);
    private final Cached<List<Station>> stations = new Cached<>(TIMETABLE_LIFETIME, this::loadStations);
    private final Map<String, Cached<List<BoardEntry>>> boards = new ConcurrentHashMap<>();
    private final Map<String, Cached<List<Connection>>> connections = new ConcurrentHashMap<>();
    private final Map<String, Cached<Optional<UsualDelays>>> usualDelays = new ConcurrentHashMap<>();
    private final Map<FareQuestion, Cached<Optional<Integer>>> fares = new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<Snapshot> snapshots = new ConcurrentLinkedDeque<>();
    private final ReentrantLock mapLock = new ReentrantLock();
    private volatile Loaded<List<MapItem>> map;
    private volatile Instant mapRefreshAt;

    public RailRadarTrainDataProvider(RailRadarApi api, Duration mapRefreshEvery, RefreshPolicy refreshPolicy,
                                      Clock clock, Executor executor) {
        this.api = api;
        this.mapRefreshEvery = mapRefreshEvery;
        this.refreshPolicy = refreshPolicy;
        this.clock = clock;
        this.executor = executor;
    }

    @Override
    public List<TrainListing> search(String query, int limit) {
        String needle = query.toLowerCase(Locale.ROOT);
        return allTrains().stream()
                .filter(train -> train.number().startsWith(needle) || contains(train.name(), needle)
                        || contains(train.from(), needle) || contains(train.to(), needle))
                .sorted(Comparator.comparing((TrainListing train) -> !train.number().startsWith(needle))
                        .thenComparing(train -> !contains(train.name(), needle))
                        .thenComparing(TrainListing::number))
                .limit(limit)
                .toList();
    }

    private static boolean contains(String text, String needle) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(needle);
    }

    @Override
    public List<TrainListing> allTrains() {
        return List.copyOf(directory.get().values());
    }

    @Override
    public Optional<Train> findTrain(String number) {
        // Checking the list first means a mistyped number costs nothing.
        if (!directory.get().containsKey(number)) {
            return Optional.empty();
        }
        return Optional.of(entries.computeIfAbsent(number, Entry::new).mapped().train());
    }

    @Override
    public Optional<Journey> currentJourney(String number) {
        return Optional.ofNullable(entries.get(number)).flatMap(entry -> entry.current.journey());
    }

    @Override
    public Optional<Journey> journey(String number, Instant runStart) {
        if (findTrain(number).isEmpty()) {
            return Optional.empty();
        }
        return entries.get(number).run(runStart);
    }

    @Override
    public List<Instant> runs(String number, Instant from, Instant to) {
        return findTrain(number).isEmpty() ? List.of() : entries.get(number).mapped().runs(from, to);
    }

    @Override
    public List<MapTrain> runningTrains() {
        if (map == null) {
            refreshMap();
        } else if (isMapDue()) {
            executor.execute(this::refreshMap);
        }
        if (map == null) {
            throw new DataSourceException("The map of trains is not available yet", null);
        }
        return positions(clock.instant());
    }

    private List<MapTrain> positions(Instant at) {
        return map.value().stream().flatMap(item -> toMapTrain(item, at).stream()).toList();
    }

    /** Keeps the latest answer for the replay. This covers only the times when somebody had the map open. */
    private void remember() {
        Instant now = map.at();
        snapshots.removeIf(snapshot -> snapshot.at().isBefore(now.minus(REPLAY)));
        if (snapshots.isEmpty() || !snapshots.getLast().at().plus(REPLAY_STEP).isAfter(now)) {
            snapshots.add(new Snapshot(now, positions(now)));
        }
    }

    @Override
    public List<Snapshot> recentSnapshots() {
        return List.copyOf(snapshots);
    }

    @Override
    public List<Disruption> disruptions(Duration maxAge) {
        return disruptions.get(maxAge);
    }

    @Override
    public List<Station> stations() {
        return stations.get();
    }

    private List<Station> loadStations() {
        return api.stations().entrySet().stream().map(e -> new Station(e.getKey(), e.getValue())).toList();
    }

    @Override
    public List<BoardEntry> stationBoard(String code) {
        limit(boards);
        return boards.computeIfAbsent(code, key -> new Cached<>(BOARD_LIFETIME, () -> loadBoard(key))).get();
    }

    private List<BoardEntry> loadBoard(String code) {
        List<BoardItem> trains = api.board(code).trains();
        return trains == null ? List.of() : trains.stream()
                .filter(item -> item.train() != null && item.stop() != null)
                .map(this::boardEntry)
                .toList();
    }

    private BoardEntry boardEntry(BoardItem item) {
        String number = item.train().number();
        TrainListing listed = directory.get().get(number);
        BoardLive live = item.live();
        Instant expectedArrival = item.stop().arrival() == null ? null : arrival(live);
        Instant expectedDeparture = item.stop().departure() == null ? null : departure(live);
        Duration delay = live == null || live.delayMinutes() == null ? Duration.ZERO : Duration.ofMinutes(live.delayMinutes());
        return new BoardEntry(number, item.train().name(), typeOf(number, item.train().name(), item.train().type()),
                listed == null ? null : listed.from(), listed == null ? null : listed.to(),
                expectedArrival == null ? null : expectedArrival.minus(delay), expectedArrival,
                expectedDeparture == null ? null : expectedDeparture.minus(delay), expectedDeparture,
                blankToNull(item.stop().platform()), status(live));
    }

    private static Instant arrival(BoardLive live) {
        return live == null || live.expectedArrivalTime() == null ? null : live.expectedArrivalTime().toInstant();
    }

    private static Instant departure(BoardLive live) {
        if (live == null) {
            return null;
        }
        return live.departedAt() != null ? live.departedAt().toInstant()
                : live.expectedDepartureTime() == null ? null : live.expectedDepartureTime().toInstant();
    }

    private static BoardEntry.Status status(BoardLive live) {
        return switch (live == null || live.type() == null ? "" : live.type()) {
            case "at-station" -> BoardEntry.Status.AT_STATION;
            case "upcoming" -> BoardEntry.Status.EXPECTED;
            case "departed" -> BoardEntry.Status.DEPARTED;
            case "cancelled" -> BoardEntry.Status.CANCELLED;
            default -> BoardEntry.Status.SCHEDULED;
        };
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }

    /** Today's trains, and tomorrow's too once few are left, as that costs a second request. */
    @Override
    public List<Connection> trainsBetween(String from, String to) {
        limit(connections);
        return connections.computeIfAbsent(from + " " + to, key -> new Cached<>(BETWEEN_LIFETIME, () -> {
            Instant now = clock.instant();
            LocalDate today = MappedTrain.runDate(now);
            List<Connection> found = new ArrayList<>(loadBetween(from, to, today));
            if (found.stream().filter(train -> train.departure().isAfter(now)).count() < ENOUGH_TODAY) {
                found.addAll(loadBetween(from, to, today.plusDays(1)));
            }
            return List.copyOf(found);
        })).get();
    }

    private List<Connection> loadBetween(String from, String to, LocalDate date) {
        List<BetweenItem> trains = api.between(from, to, date).trains();
        return trains == null ? List.of() : trains.stream()
                .filter(item -> item.train() != null && item.from() != null && item.from().departure() != null)
                .map(item -> connection(item, date))
                .toList();
    }

    private static Connection connection(BetweenItem item, LocalDate date) {
        Instant departure = date.atTime(LocalTime.parse(item.from().departure())).atZone(MappedTrain.INDIA).toInstant();
        BoardLive live = item.live();
        return new Connection(item.train().number(), item.train().name(),
                typeOf(item.train().number(), item.train().name(), item.train().type()), departure,
                departure.plusSeconds(Math.round(item.duration() * 60)), item.distance(),
                live == null || live.delayMinutes() == null ? null : Duration.ofMinutes(live.delayMinutes()),
                live != null && "cancelled".equals(live.type()));
    }

    @Override
    public Optional<UsualDelays> usualDelays(String number) {
        limit(usualDelays);
        return usualDelays.computeIfAbsent(number, key -> new Cached<>(TIMETABLE_LIFETIME, () -> {
            var report = api.delays(key);
            if (report.route() == null || report.route().isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new UsualDelays(report.route().stream()
                    .map(stop -> new UsualDelays.AtStation(stop.stationCode(), stop.stationName(),
                            stop.arrivalDelayMinutes() == null ? 0 : stop.arrivalDelayMinutes()))
                    .toList(), report.summary() == null ? null : report.summary().punctualityPercentage()));
        })).get();
    }

    /** Old answers are dropped all at once, which only costs a request if somebody asks again. */
    private static void limit(Map<?, ?> answers) {
        if (answers.size() > MAX_BOARDS) {
            answers.clear();
        }
    }

    private List<Disruption> loadDisruptions() {
        List<ExceptionItem> trains = api.exceptions().trains();
        return trains == null ? List.of() : trains.stream()
                .filter(train -> train.trainNumber() != null && train.trainName() != null)
                .map(train -> new Disruption(train.trainNumber(), train.trainName(),
                        typeOf(train.trainNumber(), train.trainName(), train.trainType()), train.sourceStationName(),
                        train.destinationStationName(), train.startDate(), kind(train.primaryType()), train.message()))
                .toList();
    }

    private static Disruption.Kind kind(String type) {
        return switch (type == null ? "" : type.toUpperCase(Locale.ROOT)) {
            case "CANCELLED" -> Disruption.Kind.CANCELLED;
            case "PARTIALLY_CANCELLED", "PARTIAL_SOURCE", "PARTIAL_DESTINATION" -> Disruption.Kind.PARTLY_CANCELLED;
            case "DIVERTED" -> Disruption.Kind.DIVERTED;
            case "RESCHEDULED" -> Disruption.Kind.RESCHEDULED;
            default -> Disruption.Kind.OTHER;
        };
    }

    private record FareQuestion(String number, String from, String to, TravelClass travelClass, LocalDate date) {
    }

    @Override
    public Optional<Integer> fare(String number, String from, String to, TravelClass travelClass, LocalDate date) {
        LocalDate today = MappedTrain.runDate(clock.instant());
        fares.keySet().removeIf(question -> question.date().isBefore(today.minusDays(1)));
        return fares.computeIfAbsent(new FareQuestion(number, from, to, travelClass, date),
                question -> new Cached<>(TIMETABLE_LIFETIME, () -> {
                    var breakdown = api.fare(number, from, to, travelClass.code(), date).breakdown();
                    return Optional.ofNullable(breakdown == null ? null : breakdown.totalFare())
                            .filter(rupees -> rupees > 0)
                            .map(rupees -> (int) Math.round(rupees));
                })).get();
    }

    private boolean isMapDue() {
        return mapRefreshAt == null || !clock.instant().isBefore(mapRefreshAt);
    }

    private void refreshMap() {
        mapLock.lock();
        try {
            if (isMapDue()) {
                mapRefreshAt = clock.instant().plus(mapRefreshEvery);
                map = new Loaded<>(api.runningTrains(), clock.instant());
                remember();
            }
        } catch (DataSourceException e) {
            if (map == null) {
                mapRefreshAt = clock.instant().plus(FIRST_LOAD_RETRY);
            }
            log.log(System.Logger.Level.WARNING, "Could not refresh the map: " + e.getMessage());
        } finally {
            mapLock.unlock();
        }
    }

    /** Places a train between its last and next stations, moving it on for the time since the feed was read. */
    private Optional<MapTrain> toMapTrain(MapItem item, Instant now) {
        if (item.lastLat() == null || item.lastLng() == null || item.nextLat() == null || item.nextLng() == null) {
            return Optional.empty();
        }
        GeoPoint last = new GeoPoint(item.lastLat(), item.lastLng());
        GeoPoint next = new GeoPoint(item.nextLat(), item.nextLng());
        double fraction = 0;
        if (item.minutesSinceStart() != null && item.lastDeparture() != null && item.nextArrival() != null
                && item.nextArrival() > item.lastDeparture()) {
            double minutes = item.minutesSinceStart() + Duration.between(map.at(), now).toMillis() / 60_000.0;
            fraction = Math.clamp((minutes - item.lastDeparture()) / (item.nextArrival() - item.lastDeparture()), 0, 1);
        }
        return Optional.of(new MapTrain(item.number(), item.name(),
                TrainType.classify(item.type(), item.name(), item.number()),
                last.towards(next, fraction), last.headingTo(next), item.nextName()));
    }

    @Override
    public Clock clock() {
        return clock;
    }

    private Map<String, TrainListing> loadDirectory() {
        List<TrainListing> trains;
        try {
            trains = api.directory().stream()
                    .filter(train -> train.number() != null && train.name() != null)
                    .map(RailRadarTrainDataProvider::listing)
                    .toList();
        } catch (DataSourceException e) {
            // Names alone are enough for searching and opening trains, which is most of the app.
            log.log(System.Logger.Level.WARNING, "Using the short list of trains: " + e.getMessage());
            trains = api.trainNames().entrySet().stream()
                    .map(train -> new TrainListing(train.getKey(), train.getValue(),
                            typeOf(train.getKey(), train.getValue(), null), null, null, null, null))
                    .toList();
        }
        return trains.stream().collect(Collectors.toUnmodifiableMap(TrainListing::number, Function.identity(), (a, b) -> a));
    }

    private static TrainListing listing(DirectoryItem train) {
        return new TrainListing(train.number(), train.name(), typeOf(train.number(), train.name(), train.type()),
                train.from(), train.to(), train.km(),
                train.minutes() == null ? null : (int) Math.round(train.minutes()));
    }

    /** The name and number say more than RailRadar's broad labels, such as "Mail/Express". */
    private static TrainType typeOf(String number, String name, String label) {
        TrainType type = TrainType.classify(null, name, number);
        return type == TrainType.OTHER ? TrainType.classify(label, name, number) : type;
    }

    private boolean isOutdated(Loaded<?> loaded) {
        return loaded == null || loaded.at().plus(TIMETABLE_LIFETIME).isBefore(clock.instant());
    }

    private record Loaded<T>(T value, Instant at) {
    }

    /** One answer, kept for a while. Simultaneous callers cause one request, and so do repeated failures. */
    private final class Cached<T> {

        private final Duration lifetime;
        private final Supplier<T> source;
        private final ReentrantLock lock = new ReentrantLock();
        private volatile T value;
        private volatile Instant loadedAt;
        private volatile Instant retryAt;
        private volatile DataSourceException failure;

        Cached(Duration lifetime, Supplier<T> source) {
            this.lifetime = lifetime;
            this.source = source;
        }

        T get() {
            return get(lifetime);
        }

        /** @param maxAge how old the answer may be */
        T get(Duration maxAge) {
            if (isDue(maxAge)) {
                lock.lock();
                try {
                    if (isDue(maxAge)) {
                        load();
                    }
                } finally {
                    lock.unlock();
                }
            }
            if (value == null) {
                throw new DataSourceException("Not available yet", failure);
            }
            return value;
        }

        private boolean isDue(Duration maxAge) {
            Instant now = clock.instant();
            boolean outdated = loadedAt == null || !now.isBefore(loadedAt.plus(maxAge));
            return outdated && (retryAt == null || !now.isBefore(retryAt));
        }

        private void load() {
            try {
                value = Objects.requireNonNull(source.get());
                loadedAt = clock.instant();
                retryAt = null;
            } catch (DataSourceException e) {
                failure = e;
                retryAt = clock.instant().plus(FIRST_LOAD_RETRY);
                log.log(System.Logger.Level.WARNING, "RailRadar request failed: " + e.getMessage());
            }
        }
    }

    /** Everything held for one train. */
    private final class Entry {

        private final String number;
        private final ReentrantLock lock = new ReentrantLock();
        private volatile Loaded<MappedTrain> mapped;
        private final LiveRun current = new LiveRun(this, null);
        private final Map<LocalDate, LiveRun> runs = new ConcurrentHashMap<>();

        Entry(String number) {
            this.number = number;
        }

        MappedTrain mapped() {
            if (isOutdated(mapped)) {
                lock.lock();
                try {
                    if (isOutdated(mapped)) {
                        mapped = new Loaded<>(load(), clock.instant());
                    }
                } finally {
                    lock.unlock();
                }
            }
            return mapped.value();
        }

        /** The run that started then. Uses what's already known if it's the one in progress. */
        Optional<Journey> run(Instant start) {
            if (current.isFresh() && current.journey != null && current.journey.scheduledStart().equals(start)) {
                return Optional.of(current.journey);
            }
            LocalDate today = MappedTrain.runDate(clock.instant());
            runs.keySet().removeIf(date -> date.isBefore(today.minusDays(KEEP_RUNS_DAYS)));
            return runs.computeIfAbsent(MappedTrain.runDate(start), date -> new LiveRun(this, date)).journey();
        }

        private MappedTrain load() {
            try {
                return MappedTrain.from(api.details(number), api.route(number));
            } catch (IllegalArgumentException e) {
                throw new DataSourceException("Unusable timetable for train " + number, e);
            }
        }
    }

    /** The latest about one run of a train. The lock means simultaneous viewers cause one request, not many. */
    private final class LiveRun {

        private final Entry train;
        private final LocalDate date;
        private final ReentrantLock lock = new ReentrantLock();
        private volatile Journey journey;
        private volatile Instant refreshAt;

        /** @param date the day the run started, or null for whichever run is in progress */
        LiveRun(Entry train, LocalDate date) {
            this.train = train;
            this.date = date;
        }

        boolean isFresh() {
            return refreshAt != null && clock.instant().isBefore(refreshAt);
        }

        Optional<Journey> journey() {
            if (refreshAt == null) {
                refresh();
            } else if (!isFresh()) {
                executor.execute(this::refresh);
            }
            return Optional.ofNullable(journey);
        }

        private void refresh() {
            lock.lock();
            try {
                if (isFresh()) {
                    return;
                }
                // Set first, so a failing source is retried at the normal pace rather than constantly.
                refreshAt = clock.instant().plus(refreshPolicy.normal());
                journey = train.mapped().journey(api.live(train.number, date));
                refreshAt = clock.instant().plus(refreshPolicy.nextRefresh(journey, clock.instant()));
            } catch (DataSourceException e) {
                // Keep the last report. Its age already tells the user how far to trust it.
                log.log(System.Logger.Level.WARNING, "No live update for train " + train.number + ": " + e.getMessage());
            } finally {
                lock.unlock();
            }
        }
    }
}
