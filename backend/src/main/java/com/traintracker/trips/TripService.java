package com.traintracker.trips;

import com.traintracker.domain.Disruption;
import com.traintracker.domain.Stop;
import com.traintracker.domain.Train;
import com.traintracker.start.LateStart;
import com.traintracker.start.LateStartService;
import com.traintracker.tracking.DataSourceException;
import com.traintracker.tracking.TrainDataProvider;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class TripService {

    /** Following a train costs requests, so it starts only when a traveller might be getting ready. */
    static final Duration FOLLOW_BEFORE_BOARDING = Duration.ofHours(3);
    /** A late train can still be boarded after its scheduled time. */
    private static final Duration LATEST_TO_ADD = Duration.ofHours(3);
    private static final Duration BOOKING_WINDOW = Duration.ofDays(60);
    private static final int MAX_DEPARTURES = 60;
    private static final int MAX_UNFINISHED = 10;
    static final int DEFAULT_LEAVE_MINUTES = 60;
    private static final int MAX_LEAVE_MINUTES = 6 * 60;

    /** Cancellations are looked up from here on, and more often once the train is close. */
    private static final Duration WATCH_BEFORE_DEPARTURE = Duration.ofHours(24);
    /** Those boarding on the second or third day learn it when the train doesn't start. */
    private static final Duration WATCH_BEFORE_START = Duration.ofHours(12);
    private static final Duration CLOSE = Duration.ofHours(6);
    private static final Duration MAX_AGE_WHEN_CLOSE = Duration.ofMinutes(30);
    private static final Duration MAX_AGE_EARLIER = Duration.ofHours(2);
    private static final Duration LATE_START_WORTH_SHOWING = Duration.ofMinutes(15);
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private static final System.Logger log = System.getLogger(TripService.class.getName());

    private final TrainDataProvider provider;
    private final TripRepository repository;
    private final LateStartService lateStarts;
    private final TripEvaluator evaluator = new TripEvaluator();

    public TripService(TrainDataProvider provider, TripRepository repository, LateStartService lateStarts) {
        this.lateStarts = lateStarts;
        this.provider = provider;
        this.repository = repository;
    }

    public record Departure(Instant runStart, Instant scheduledDeparture) {
    }

    /**
     * A trip and how it's going.
     *
     * @param progress   null while it's too early to follow, and once it's over
     * @param disruption what's announced for this run, or null
     * @param lateStart  why the train will start late or did, or null
     */
    public record TrackedTrip(Trip trip, TripProgress progress, Disruption disruption, LateStart lateStart) {
    }

    /** The runs of a train that can still be boarded at a station. */
    public List<Departure> departures(String trainNumber, String station) {
        Train train = findTrain(trainNumber);
        Duration offset = train.stops().get(TripEvaluator.indexOf(train.stops(), station)).departure();
        Instant earliest = now().minus(LATEST_TO_ADD).minus(offset);
        return provider.runs(trainNumber, earliest, now().plus(BOOKING_WINDOW)).stream()
                .limit(MAX_DEPARTURES)
                .map(start -> new Departure(start, start.plus(offset)))
                .toList();
    }

    public Trip add(String ownerHash, String trainNumber, Instant runStart, String boardingCode, String destinationCode) {
        Train train = findTrain(trainNumber);
        int boardingIndex = TripEvaluator.indexOf(train.stops(), boardingCode);
        int destinationIndex = TripEvaluator.indexOf(train.stops(), destinationCode);
        if (destinationIndex <= boardingIndex) {
            throw new InvalidTripException("Choose a destination after your boarding station");
        }
        if (departures(trainNumber, boardingCode).stream().noneMatch(run -> run.runStart().equals(runStart))) {
            throw new InvalidTripException("The train doesn't run then, or it has already left");
        }
        List<Trip> unfinished = repository.findByOwner(ownerHash, source()).stream()
                .filter(trip -> !trip.stage().isFinished())
                .toList();
        if (unfinished.stream().anyMatch(trip -> trip.trainNumber().equals(trainNumber) && trip.runStart().equals(runStart))) {
            throw new InvalidTripException("This train is already in your trips");
        }
        if (unfinished.size() >= MAX_UNFINISHED) {
            throw new InvalidTripException("You can have " + MAX_UNFINISHED + " upcoming trips at a time");
        }

        Stop boarding = train.stops().get(boardingIndex);
        Stop destination = train.stops().get(destinationIndex);
        Instant departure = runStart.plus(boarding.departure());
        Instant arrival = runStart.plus(destination.arrival());
        Trip trip = new Trip(UUID.randomUUID(), ownerHash, source(), train.number(), train.name(), train.type(), runStart,
                new Trip.Place(boarding.code(), boarding.name()), new Trip.Place(destination.code(), destination.name()),
                destination.km() - boarding.km(), TripStage.UPCOMING, departure, arrival, departure, arrival, null, null,
                null, DEFAULT_LEAVE_MINUTES, null);
        repository.insert(trip);
        return trip;
    }

    public List<TrackedTrip> trips(String ownerHash) {
        return repository.findByOwner(ownerHash, source()).stream().map(this::track).toList();
    }

    public boolean remove(String ownerHash, UUID id) {
        return repository.delete(id, ownerHash);
    }

    /** @param minutes how long before the train to be told to set off, or null for never */
    public boolean remindBefore(String ownerHash, UUID id, Integer minutes) {
        if (minutes != null && (minutes < 1 || minutes > MAX_LEAVE_MINUTES)) {
            throw new InvalidTripException("Choose up to 6 hours");
        }
        return repository.updateLeaveMinutes(id, ownerHash, minutes);
    }

    /** @param shareHash identifies the link, or null to stop sharing */
    public boolean share(String ownerHash, UUID id, String shareHash) {
        return repository.updateShare(id, ownerHash, shareHash);
    }

    public Optional<TrackedTrip> shared(String shareHash) {
        return repository.findByShare(shareHash, source()).map(this::track);
    }

    /** Remembers which platform the traveller knows about. */
    public void platformAnnounced(TrackedTrip tracked) {
        String platform = tracked.progress() == null ? null : tracked.progress().boardingPlatform();
        if (platform != null && !platform.equals(tracked.trip().announcedPlatform())) {
            repository.updateAnnouncedPlatform(tracked.trip().id(), platform);
        }
    }

    /** Moves every trip on. Runs in the background, so trips progress while nobody has the app open. */
    public List<TrackedTrip> updateAll() {
        List<TrackedTrip> updated = new ArrayList<>();
        for (Trip trip : repository.findUnfinished(source())) {
            try {
                updated.add(track(trip));
            } catch (RuntimeException e) {
                // One trip that can't be updated must not hold up the others.
                log.log(System.Logger.Level.WARNING, "Could not update trip on train " + trip.trainNumber(), e);
            }
        }
        return updated;
    }

    public Instant now() {
        return provider.clock().instant();
    }

    private TrackedTrip track(Trip trip) {
        if (trip.stage().isFinished()) {
            return new TrackedTrip(trip, null, null, null);
        }
        Disruption disruption = trip.stage() == TripStage.ON_BOARD ? null : disruption(trip);
        if (disruption != null && disruption.kind() == Disruption.Kind.CANCELLED) {
            // By now it's certain, and the source may soon stop listing it.
            boolean over = !now().isBefore(trip.runStart());
            Trip updated = over ? trip.cancelled() : trip;
            if (over) {
                repository.updateProgress(updated);
            }
            return new TrackedTrip(updated, null, over ? null : disruption, null);
        }
        boolean tooEarly = now().isBefore(trip.scheduledDeparture().minus(FOLLOW_BEFORE_BOARDING));
        Optional<TripProgress> progress = tooEarly ? Optional.empty() : progress(trip);
        Trip updated = progress.map(trip::with).orElse(trip);
        if (!updated.equals(trip)) {
            repository.updateProgress(updated);
        }
        if (updated.stage().isFinished()) {
            return new TrackedTrip(updated, null, null, null);
        }
        return new TrackedTrip(updated, progress.orElse(null), disruption,
                updated.stage() == TripStage.ON_BOARD ? null : lateStart(updated));
    }

    /** What's announced for exactly this run. */
    private Disruption disruption(Trip trip) {
        Duration left = Duration.between(now(), trip.scheduledDeparture());
        boolean startsSoon = !now().isBefore(trip.runStart().minus(WATCH_BEFORE_START));
        if (left.compareTo(WATCH_BEFORE_DEPARTURE) > 0 && !startsSoon) {
            return null;
        }
        LocalDate date = LocalDate.ofInstant(trip.runStart(), INDIA);
        try {
            return provider.disruptions(left.compareTo(CLOSE) > 0 ? MAX_AGE_EARLIER : MAX_AGE_WHEN_CLOSE).stream()
                    .filter(change -> change.number().equals(trip.trainNumber()) && date.equals(change.startDate()))
                    .min(Comparator.comparing(Disruption::kind))
                    .orElse(null);
        } catch (DataSourceException e) {
            log.log(System.Logger.Level.WARNING, "Could not look up cancellations: " + e.getMessage());
            return null;
        }
    }

    private LateStart lateStart(Trip trip) {
        try {
            return lateStarts.check(trip.trainNumber(), trip.runStart())
                    .filter(late -> late.likelyDelay().compareTo(LATE_START_WORTH_SHOWING) >= 0)
                    .orElse(null);
        } catch (DataSourceException e) {
            log.log(System.Logger.Level.WARNING, "Could not check the incoming train: " + e.getMessage());
            return null;
        }
    }

    private Optional<TripProgress> progress(Trip trip) {
        try {
            return provider.journey(trip.trainNumber(), trip.runStart())
                    .map(journey -> evaluator.evaluate(trip, journey, now()));
        } catch (DataSourceException e) {
            log.log(System.Logger.Level.WARNING, "No update for the trip on train " + trip.trainNumber() + ": " + e.getMessage());
            return Optional.empty();
        }
    }

    private Train findTrain(String number) {
        return provider.findTrain(number).orElseThrow(() -> new InvalidTripException("No such train"));
    }

    private String source() {
        return provider.simulated() ? "DEMO" : "LIVE";
    }
}
