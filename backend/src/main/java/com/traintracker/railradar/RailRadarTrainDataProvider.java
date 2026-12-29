package com.traintracker.railradar;

import com.traintracker.domain.Disruption;
import com.traintracker.domain.GeoPoint;
import com.traintracker.domain.Journey;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Snapshot;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainListing;
import com.traintracker.domain.TrainType;
import com.traintracker.domain.TravelClass;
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

    private static final Duration DISRUPTIONS_LIFETIME = Duration.ofMinutes(30);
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
    private final Cached<List<Disruption>> disruptions = new Cached<>(DISRUPTIONS_LIFETIME, this::loadDisruptions);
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
    public List<Disruption> disruptions() {
        return disruptions.get();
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
        private volatile Instant refreshAt;
        private volatile DataSourceException failure;

        Cached(Duration lifetime, Supplier<T> source) {
            this.lifetime = lifetime;
            this.source = source;
        }

        T get() {
            if (isDue()) {
                lock.lock();
                try {
                    if (isDue()) {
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

        private boolean isDue() {
            return refreshAt == null || !clock.instant().isBefore(refreshAt);
        }

        private void load() {
            try {
                value = Objects.requireNonNull(source.get());
                refreshAt = clock.instant().plus(lifetime);
            } catch (DataSourceException e) {
                failure = e;
                refreshAt = clock.instant().plus(FIRST_LOAD_RETRY);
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
