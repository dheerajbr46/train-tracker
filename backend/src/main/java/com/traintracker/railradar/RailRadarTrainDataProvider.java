package com.traintracker.railradar;

import com.traintracker.domain.GeoPoint;
import com.traintracker.domain.Journey;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainListing;
import com.traintracker.domain.TrainType;
import com.traintracker.railradar.RailRadarApi.MapItem;
import com.traintracker.tracking.DataSourceException;
import com.traintracker.tracking.RefreshPolicy;
import com.traintracker.tracking.TrainDataProvider;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Real train data from RailRadar, spending as few requests as possible: one for the list of trains, two
 * the first time a train is opened, then one per refresh while somebody is watching it, as {@link RefreshPolicy} decides. The map of all
 * trains is one request per refresh while somebody has it open.
 */
public final class RailRadarTrainDataProvider implements TrainDataProvider {

    private static final Duration TIMETABLE_LIFETIME = Duration.ofHours(24);

    private static final System.Logger log = System.getLogger(RailRadarTrainDataProvider.class.getName());

    /** Without this, every viewer would repeat a failing first request. */
    private static final Duration FIRST_LOAD_RETRY = Duration.ofSeconds(30);

    private final RailRadarApi api;
    private final Duration mapRefreshEvery;
    private final RefreshPolicy refreshPolicy;
    private final Clock clock;
    private final Executor executor;

    private final ReentrantLock namesLock = new ReentrantLock();
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private volatile Loaded<Map<String, String>> names;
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
        return names().entrySet().stream()
                .filter(train -> train.getKey().startsWith(needle)
                        || train.getValue().toLowerCase(Locale.ROOT).contains(needle))
                .sorted(Comparator
                        .comparing((Map.Entry<String, String> train) -> !train.getKey().startsWith(needle))
                        .thenComparing(Map.Entry::getKey))
                .limit(limit)
                .map(train -> new TrainListing(train.getKey(), train.getValue(),
                        TrainType.classify(null, train.getValue(), train.getKey()), null, null))
                .toList();
    }

    @Override
    public Optional<Train> findTrain(String number) {
        // Checking the list first means a mistyped number costs nothing.
        if (!names().containsKey(number)) {
            return Optional.empty();
        }
        return Optional.of(entries.computeIfAbsent(number, Entry::new).mapped().train());
    }

    @Override
    public Optional<Journey> currentJourney(String number) {
        return Optional.ofNullable(entries.get(number)).flatMap(Entry::journey);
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
        Instant now = clock.instant();
        return map.value().stream().flatMap(item -> toMapTrain(item, now).stream()).toList();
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

    private Map<String, String> names() {
        if (isOutdated(names)) {
            namesLock.lock();
            try {
                if (isOutdated(names)) {
                    names = new Loaded<>(api.trainNames(), clock.instant());
                }
            } finally {
                namesLock.unlock();
            }
        }
        return names.value();
    }

    private boolean isOutdated(Loaded<?> loaded) {
        return loaded == null || loaded.at().plus(TIMETABLE_LIFETIME).isBefore(clock.instant());
    }

    private record Loaded<T>(T value, Instant at) {
    }

    /** Everything held for one train. The lock makes sure simultaneous viewers cause one request, not many. */
    private final class Entry {

        private final String number;
        private final ReentrantLock lock = new ReentrantLock();
        private volatile Loaded<MappedTrain> mapped;
        private volatile Journey journey;
        private volatile Instant refreshAt;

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

        Optional<Journey> journey() {
            if (refreshAt == null) {
                refresh();
            } else if (!clock.instant().isBefore(refreshAt)) {
                executor.execute(this::refresh);
            }
            return Optional.ofNullable(journey);
        }

        private MappedTrain load() {
            try {
                return MappedTrain.from(api.details(number), api.route(number));
            } catch (IllegalArgumentException e) {
                throw new DataSourceException("Unusable timetable for train " + number, e);
            }
        }

        private void refresh() {
            lock.lock();
            try {
                if (refreshAt != null && clock.instant().isBefore(refreshAt)) {
                    return;
                }
                // Set first, so a failing source is retried at the normal pace rather than constantly.
                refreshAt = clock.instant().plus(refreshPolicy.normal());
                journey = mapped().journey(api.live(number));
                refreshAt = clock.instant().plus(refreshPolicy.nextRefresh(journey, clock.instant()));
            } catch (DataSourceException e) {
                // Keep the last report. Its age already tells the user how far to trust it.
                log.log(System.Logger.Level.WARNING, "No live update for train " + number + ": " + e.getMessage());
            } finally {
                lock.unlock();
            }
        }
    }
}
