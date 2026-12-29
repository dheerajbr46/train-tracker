package com.traintracker.simulation;

import com.traintracker.domain.ActualTimes;
import com.traintracker.domain.Disruption;
import com.traintracker.domain.Journey;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Observation;
import com.traintracker.domain.Snapshot;
import com.traintracker.domain.Stop;
import com.traintracker.domain.Timetable;
import com.traintracker.domain.TrackLine;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainListing;
import com.traintracker.tracking.PositionEstimator;
import com.traintracker.tracking.TrainDataProvider;
import com.traintracker.tracking.TrainPosition;
import com.traintracker.tracking.TrainStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Imitates a real feed: a report every few minutes, a delay that drifts, and one stretch with no signal,
 * so every state in the UI can be seen. Trains repeat their journey after a short break.
 */
public final class SimulatedTrainDataProvider implements TrainDataProvider {

    private static final Duration REPORT_EVERY = Duration.ofMinutes(3);
    private static final Duration TURNAROUND = Duration.ofHours(2);
    private static final Duration WAIT_BEFORE_START = Duration.ofMinutes(10);
    private static final double NO_SIGNAL_FROM = 0.45;
    private static final double NO_SIGNAL_TO = 0.58;
    private static final Duration REPLAY = Duration.ofHours(24);
    private static final Duration REPLAY_STEP = Duration.ofMinutes(20);
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final Map<String, Train> trains = new LinkedHashMap<>();
    private final Map<String, TrackLine> lines = new HashMap<>();
    private final PositionEstimator estimator = new PositionEstimator();
    private final Clock clock;
    private final double clockRate;
    private final Instant epoch;

    public SimulatedTrainDataProvider(Clock realClock, double clockRate) {
        if (clockRate <= 0) {
            throw new IllegalArgumentException("clockRate must be positive");
        }
        this.clock = new ScaledClock(realClock, clockRate);
        this.clockRate = clockRate;
        this.epoch = clock.instant();
        DemoTrains.create().forEach(train -> {
            trains.put(train.number(), train);
            lines.put(train.number(), new TrackLine(train.path()));
        });
    }

    @Override
    public List<TrainListing> allTrains() {
        return trains.values().stream().map(SimulatedTrainDataProvider::listing).toList();
    }

    private static TrainListing listing(Train train) {
        return new TrainListing(train.number(), train.name(), train.type(), train.origin().name(),
                train.destination().name(), train.destination().km(), (int) train.destination().arrival().toMinutes());
    }

    @Override
    public List<TrainListing> search(String query, int limit) {
        String needle = query.toLowerCase(Locale.ROOT);
        return trains.values().stream()
                .filter(train -> matches(train, needle))
                .limit(limit)
                .map(SimulatedTrainDataProvider::listing)
                .toList();
    }

    private static boolean matches(Train train, String needle) {
        return train.number().startsWith(needle)
                || train.name().toLowerCase(Locale.ROOT).contains(needle)
                || train.stops().stream().anyMatch(stop -> stop.name().toLowerCase(Locale.ROOT).startsWith(needle)
                        || stop.code().toLowerCase(Locale.ROOT).equals(needle));
    }

    @Override
    public Optional<Train> findTrain(String number) {
        return Optional.ofNullable(trains.get(number));
    }

    @Override
    public Optional<Journey> currentJourney(String number) {
        return findTrain(number).flatMap(train -> journey(number, scheduledStart(train, clock.instant())));
    }

    @Override
    public Optional<Journey> journey(String number, Instant runStart) {
        return findTrain(number).map(train -> {
            Observation latest = latestReport(train, runStart, clock.instant());
            return new Journey(train, runStart, latest, actualTimes(train, runStart, latest));
        });
    }

    @Override
    public List<Instant> runs(String number, Instant from, Instant to) {
        return findTrain(number).stream().flatMap(train -> {
            Duration cycle = cycle(train);
            Instant first = scheduledStart(train, from.plus(cycle).minus(WAIT_BEFORE_START));
            return Stream.iterate(first, start -> !start.isAfter(to), start -> start.plus(cycle))
                    .filter(start -> !start.isBefore(from));
        }).toList();
    }

    @Override
    public List<MapTrain> runningTrains() {
        Instant now = clock.instant();
        return trains.values().stream().flatMap(train -> runningTrain(train, now).stream()).toList();
    }

    private Optional<MapTrain> runningTrain(Train train, Instant now) {
        TrainPosition position = estimator.estimate(
                new Journey(train, scheduledStart(train, now), latestReport(train, scheduledStart(train, now), now)), now);
        if (position.status() == TrainStatus.NOT_STARTED || position.status() == TrainStatus.ARRIVED) {
            return Optional.empty();
        }
        TrackLine line = lines.get(train.number());
        return Optional.of(new MapTrain(train.number(), train.name(), train.type(), line.pointAt(position.km()),
                line.headingAt(position.km()), train.stops().get(position.nextStopIndex()).name()));
    }

    @Override
    public List<Snapshot> recentSnapshots() {
        Instant now = clock.instant();
        List<Snapshot> snapshots = new ArrayList<>();
        for (Instant at = now.minus(REPLAY); !at.isAfter(now); at = at.plus(REPLAY_STEP)) {
            Instant moment = at;
            snapshots.add(new Snapshot(at, trains.values().stream()
                    .flatMap(train -> positionAt(train, moment).stream()).toList()));
        }
        return snapshots;
    }

    private Optional<MapTrain> positionAt(Train train, Instant at) {
        double km = actualKm(train, Duration.between(scheduledStart(train, at), at));
        if (km <= 0 || km >= train.destination().km()) {
            return Optional.empty();
        }
        TrackLine line = lines.get(train.number());
        return Optional.of(new MapTrain(train.number(), train.name(), train.type(), line.pointAt(km),
                line.headingAt(km), null));
    }

    /** All for tomorrow, so that no train is both cancelled and moving on the map. */
    @Override
    public List<Disruption> disruptions() {
        LocalDate tomorrow = LocalDate.ofInstant(clock.instant(), INDIA).plusDays(1);
        List<Train> all = List.copyOf(trains.values());
        return List.of(
                disruption(all.get(40), tomorrow, Disruption.Kind.CANCELLED, "Track work"),
                disruption(all.get(97), tomorrow, Disruption.Kind.CANCELLED, "Fog"),
                disruption(all.get(19), tomorrow, Disruption.Kind.DIVERTED, "Runs on another route because of track work"),
                disruption(all.get(6), tomorrow, Disruption.Kind.RESCHEDULED, "Leaves 2 hours later than usual"));
    }

    private static Disruption disruption(Train train, LocalDate date, Disruption.Kind kind, String message) {
        return new Disruption(train.number(), train.name(), train.type(), train.origin().name(),
                train.destination().name(), date, kind, message);
    }

    @Override
    public Clock clock() {
        return clock;
    }

    @Override
    public double clockRate() {
        return clockRate;
    }

    @Override
    public boolean simulated() {
        return true;
    }

    private Instant scheduledStart(Train train, Instant now) {
        Duration cycle = cycle(train);
        Instant firstStart = epoch.minus(headStart(train));
        long run = Math.floorDiv(Duration.between(firstStart, now).plus(WAIT_BEFORE_START).toMillis(), cycle.toMillis());
        return firstStart.plusMillis(run * cycle.toMillis());
    }

    private static Duration cycle(Train train) {
        return train.destination().arrival().plus(TURNAROUND);
    }

    /** When the train really reached and left each stop, up to its latest report. */
    private static Map<String, ActualTimes> actualTimes(Train train, Instant start, Observation latest) {
        Map<String, ActualTimes> times = new HashMap<>();
        if (latest == null) {
            return times;
        }
        Duration minute = Duration.ofMinutes(1);
        Duration reported = Duration.between(start, latest.observedAt());
        Duration at = Duration.ZERO;
        for (Stop stop : train.stops()) {
            while (at.compareTo(reported) <= 0 && actualKm(train, at) < stop.km()) {
                at = at.plus(minute);
            }
            if (at.compareTo(reported) > 0) {
                break;
            }
            Duration arrival = at;
            while (at.compareTo(reported) <= 0 && actualKm(train, at) <= stop.km()) {
                at = at.plus(minute);
            }
            boolean left = at.compareTo(reported) <= 0;
            times.put(stop.code(), new ActualTimes(start.plus(arrival), left ? start.plus(at) : null));
        }
        return times;
    }

    /** Trains are already under way at the start, spread out along their routes. After the first few, some rest. */
    private static Duration headStart(Train train) {
        int index = Integer.parseInt(train.number()) - 1;
        double fraction = (0.12 + index * 0.618034) % 1;
        Duration spread = index < DemoTrains.ONE_OF_EACH ? train.destination().arrival() : cycle(train);
        return Duration.ofMinutes(Math.round(fraction * spread.toMinutes()));
    }

    private Observation latestReport(Train train, Instant start, Instant now) {
        long elapsed = Duration.between(start, now).toMillis();
        long slot = Math.floorDiv(elapsed, REPORT_EVERY.toMillis());
        long firstSlot = -WAIT_BEFORE_START.toMillis() / REPORT_EVERY.toMillis();
        for (long candidate = slot; candidate >= firstSlot; candidate--) {
            Duration at = REPORT_EVERY.multipliedBy(candidate);
            double km = actualKm(train, at);
            if (km >= train.destination().km() && actualKm(train, at.minus(REPORT_EVERY)) >= km) {
                continue; // Already there at the previous report, so this is not the arrival.
            }
            double progress = km / train.destination().km();
            if (progress < NO_SIGNAL_FROM || progress > NO_SIGNAL_TO) {
                return new Observation(km, start.plus(at));
            }
        }
        return null;
    }

    private static double actualKm(Train train, Duration elapsed) {
        double minutes = Math.max(0, elapsed.toMillis() / 60_000.0);
        double delayMinutes = 12 * (1 - Math.exp(-minutes / 50)) + 3 * Math.sin(minutes / 25);
        return new Timetable(train).kmAt(elapsed.minusMillis(Math.round(Math.max(0, delayMinutes) * 60_000)));
    }
}
