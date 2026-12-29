package com.traintracker.simulation;

import com.traintracker.domain.ActualTimes;
import com.traintracker.domain.BoardEntry;
import com.traintracker.domain.Connection;
import com.traintracker.domain.Disruption;
import com.traintracker.domain.Journey;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Observation;
import com.traintracker.domain.Snapshot;
import com.traintracker.domain.Station;
import com.traintracker.domain.Stop;
import com.traintracker.domain.Timetable;
import com.traintracker.domain.TrackLine;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainListing;
import com.traintracker.domain.UsualDelays;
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
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Imitates a real feed: a report every few minutes, a delay that drifts, and one stretch with no signal,
 * so every state in the UI can be seen. Trains repeat their journey after a short break. In some pairs one
 * train arrives hours late, which makes the other start late, and a few trains are cancelled every other day.
 */
public final class SimulatedTrainDataProvider implements TrainDataProvider {

    private static final Duration REPORT_EVERY = Duration.ofMinutes(3);
    private static final Duration TURNAROUND = Duration.ofHours(2);
    private static final Duration WAIT_BEFORE_START = Duration.ofMinutes(10);
    private static final double NO_SIGNAL_FROM = 0.45;
    private static final double NO_SIGNAL_TO = 0.58;
    /** How late the first of a troubled pair arrives, and therefore how late the second one starts. */
    private static final double INCOMING_LATE = 255;
    private static final double STARTS_LATE = 205;
    /** Long enough to make up most of a late start. */
    private static final Duration TROUBLED_MIN_LENGTH = Duration.ofHours(14);
    private static final Duration REPLAY = Duration.ofHours(24);
    private static final Duration BOARD_BEHIND = Duration.ofHours(5);
    private static final Duration BOARD_AHEAD = Duration.ofHours(4);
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
        return findTrain(number).flatMap(train -> journey(number, currentStart(train, clock.instant())));
    }

    @Override
    public Optional<Journey> journey(String number, Instant runStart) {
        return findTrain(number).filter(train -> !isCancelled(train, runStart)).map(train -> {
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
        Instant start = currentStart(train, now);
        TrainPosition position = estimator.estimate(new Journey(train, start, latestReport(train, start, now)), now);
        if (isCancelled(train, start) || position.status() == TrainStatus.NOT_STARTED || position.status() == TrainStatus.ARRIVED) {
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
        Instant start = currentStart(train, at);
        double km = actualKm(train, Duration.between(start, at));
        if (isCancelled(train, start) || km <= 0 || km >= train.destination().km()) {
            return Optional.empty();
        }
        TrackLine line = lines.get(train.number());
        return Optional.of(new MapTrain(train.number(), train.name(), train.type(), line.pointAt(km),
                line.headingAt(km), null));
    }

    @Override
    public List<Disruption> disruptions(Duration maxAge) {
        LocalDate today = indianDate(clock.instant());
        List<Disruption> disruptions = new ArrayList<>();
        for (Train train : trains.values()) {
            for (LocalDate date : List.of(today, today.plusDays(1))) {
                if (isOftenCancelled(train) && isCancelledOn(date)) {
                    disruptions.add(disruption(train, date, Disruption.Kind.CANCELLED, "Track work"));
                }
            }
        }
        List<Train> all = List.copyOf(trains.values());
        disruptions.add(disruption(all.get(19), today.plusDays(1), Disruption.Kind.DIVERTED,
                "Runs on another route because of track work"));
        return disruptions;
    }

    @Override
    public List<Station> stations() {
        return trains.values().stream().flatMap(train -> train.stops().stream())
                .map(stop -> new Station(stop.code(), stop.name()))
                .distinct()
                .toList();
    }

    @Override
    public List<BoardEntry> stationBoard(String code) {
        Instant now = clock.instant();
        return trains.values().stream()
                .flatMap(train -> stopIndex(train, code).boxed()
                        .flatMap(index -> runsAt(train, index, now.minus(BOARD_BEHIND), now.plus(BOARD_AHEAD)).stream()
                                .map(start -> boardEntry(train, index, start, now))))
                .toList();
    }

    private static IntStream stopIndex(Train train, String code) {
        return IntStream.range(0, train.stops().size()).filter(i -> train.stops().get(i).code().equals(code));
    }

    /** Runs due to leave a stop in this period, or to reach it where they end. */
    private List<Instant> runsAt(Train train, int index, Instant from, Instant to) {
        Duration offset = train.stops().get(index).departure();
        return runs(train.number(), from.minus(offset), to.minus(offset));
    }

    private BoardEntry boardEntry(Train train, int index, Instant start, Instant now) {
        Stop stop = train.stops().get(index);
        boolean starts = index == 0;
        boolean ends = index == train.stops().size() - 1;
        Optional<Journey> journey = journey(train.number(), start);
        Instant scheduledArrival = starts ? null : start.plus(stop.arrival());
        Instant scheduledDeparture = ends ? null : start.plus(stop.departure());
        if (journey.isEmpty()) {
            return new BoardEntry(train.number(), train.name(), train.type(), train.origin().name(),
                    train.destination().name(), scheduledArrival, scheduledArrival, scheduledDeparture,
                    scheduledDeparture, stop.platform(), BoardEntry.Status.CANCELLED);
        }
        TrainPosition position = estimator.estimate(journey.get(), now);
        TrainPosition.StopTime time = position.stops().get(index);
        boolean here = position.status() == TrainStatus.AT_STATION && position.nextStopIndex() == index + 1
                || ends && position.status() == TrainStatus.ARRIVED;
        boolean passed = position.status() != TrainStatus.NOT_STARTED && position.nextStopIndex() > index;
        BoardEntry.Status status = here ? BoardEntry.Status.AT_STATION : passed ? BoardEntry.Status.DEPARTED
                : position.status() == TrainStatus.NOT_STARTED ? BoardEntry.Status.SCHEDULED : BoardEntry.Status.EXPECTED;
        return new BoardEntry(train.number(), train.name(), train.type(), train.origin().name(),
                train.destination().name(), scheduledArrival, starts ? null : time.expectedArrival(),
                scheduledDeparture, ends ? null : time.expectedDeparture(), stop.platform(), status);
    }

    @Override
    public List<Connection> trainsBetween(String from, String to, Instant after) {
        Instant now = clock.instant();
        List<Connection> connections = new ArrayList<>();
        for (Train train : trains.values()) {
            stopIndex(train, from).forEach(a -> stopIndex(train, to).filter(b -> b > a).forEach(b -> {
                Stop boarding = train.stops().get(a);
                Stop destination = train.stops().get(b);
                for (Instant start : runsAt(train, a, after.minus(Duration.ofHours(6)), after.plus(Duration.ofHours(24)))) {
                    Optional<Journey> journey = journey(train.number(), start);
                    Duration delay = journey.filter(run -> run.latest() != null)
                            .map(run -> estimator.estimate(run, now).delay()).orElse(null);
                    connections.add(new Connection(train.number(), train.name(), train.type(),
                            start.plus(boarding.departure()), start.plus(destination.arrival()),
                            destination.km() - boarding.km(), delay, journey.isEmpty()));
                }
            }));
        }
        return connections;
    }

    @Override
    public Optional<UsualDelays> usualDelays(String number) {
        return findTrain(number).map(train -> {
            List<UsualDelays.AtStation> stations = train.stops().stream()
                    .map(stop -> new UsualDelays.AtStation(stop.code(), stop.name(),
                            (int) Math.round(delayMinutes(train, stop.arrival().toMinutes()))))
                    .toList();
            return new UsualDelays(stations, stations.getLast().minutes() > 30 ? 21.0 : 84.0);
        });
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

    /** Like the above, but a train that's still out on its previous run finishes that first. */
    private Instant currentStart(Train train, Instant now) {
        Instant start = scheduledStart(train, now);
        Instant previous = start.minus(cycle(train));
        boolean stillOut = actualKm(train, Duration.between(previous, now)) < train.destination().km();
        return stillOut ? previous : start;
    }

    private static LocalDate indianDate(Instant instant) {
        return LocalDate.ofInstant(instant, INDIA);
    }

    private static boolean isCancelled(Train train, Instant start) {
        return isOftenCancelled(train) && isCancelledOn(indianDate(start));
    }

    private static boolean isOftenCancelled(Train train) {
        return pairIndex(train) % 60 == 4 && isFirstOfPair(train);
    }

    private static boolean isCancelledOn(LocalDate date) {
        return date.toEpochDay() % 2 == 0;
    }

    /** Which pair a train belongs to, or -1 for those that come one of each kind. */
    private static int pairIndex(Train train) {
        int number = Integer.parseInt(train.number());
        return number < DemoTrains.FIRST_PAIR ? -1 : (number - DemoTrains.FIRST_PAIR) / 2;
    }

    private static boolean isFirstOfPair(Train train) {
        return Integer.parseInt(train.number()) % 2 == 1;
    }

    private static boolean isTroubled(Train train) {
        return pairIndex(train) % 5 == 2 && train.destination().arrival().compareTo(TROUBLED_MIN_LENGTH) >= 0;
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

    /**
     * Trains are already under way at the start, spread out along their routes. The two trains of a pair start
     * together from opposite ends, so each one's coaches arrive in time to become the other.
     */
    private static Duration headStart(Train train) {
        int pair = pairIndex(train);
        int index = pair < 0 ? Integer.parseInt(train.number()) - 1 : pair + 1000;
        double fraction = (0.12 + index * 0.618034) % 1;
        Duration spread = pair < 0 ? train.destination().arrival() : cycle(train);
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
        return new Timetable(train).kmAt(elapsed.minusMillis(Math.round(delayMinutes(train, minutes) * 60_000)));
    }

    private static double delayMinutes(Train train, double minutes) {
        double length = train.destination().arrival().toMinutes();
        if (isTroubled(train) && !isFirstOfPair(train)) {
            double sinceStart = minutes - STARTS_LATE;
            return sinceStart < 0 ? STARTS_LATE : STARTS_LATE * Math.max(0, 1 - sinceStart / length) + drift(sinceStart);
        }
        return drift(minutes) + (isTroubled(train) ? INCOMING_LATE * Math.min(1, minutes / length) : 0);
    }

    private static double drift(double minutes) {
        return Math.max(0, 12 * (1 - Math.exp(-minutes / 50)) + 3 * Math.sin(minutes / 25));
    }
}
