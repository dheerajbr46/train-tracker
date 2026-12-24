package com.traintracker.trips;

import com.traintracker.domain.Stop;
import com.traintracker.domain.Train;
import com.traintracker.tracking.DataSourceException;
import com.traintracker.tracking.TrainDataProvider;

import java.time.Duration;
import java.time.Instant;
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

    private static final System.Logger log = System.getLogger(TripService.class.getName());

    private final TrainDataProvider provider;
    private final TripRepository repository;
    private final TripEvaluator evaluator = new TripEvaluator();

    public TripService(TrainDataProvider provider, TripRepository repository) {
        this.provider = provider;
        this.repository = repository;
    }

    public record Departure(Instant runStart, Instant scheduledDeparture) {
    }

    /** A trip and how it's going. Progress is null while it's too early to follow, and once it's completed. */
    public record TrackedTrip(Trip trip, TripProgress progress) {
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
                .filter(trip -> trip.stage() != TripStage.COMPLETED)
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
                destination.km() - boarding.km(), TripStage.UPCOMING, departure, arrival, departure, arrival, null, null);
        repository.insert(trip);
        return trip;
    }

    public List<TrackedTrip> trips(String ownerHash) {
        return repository.findByOwner(ownerHash, source()).stream().map(this::track).toList();
    }

    public boolean remove(String ownerHash, UUID id) {
        return repository.delete(id, ownerHash);
    }

    /** Moves every trip on. Runs in the background, so trips progress while nobody has the app open. */
    public void updateAll() {
        for (Trip trip : repository.findUnfinished(source())) {
            try {
                track(trip);
            } catch (RuntimeException e) {
                // One trip that can't be updated must not hold up the others.
                log.log(System.Logger.Level.WARNING, "Could not update trip on train " + trip.trainNumber(), e);
            }
        }
    }

    public Instant now() {
        return provider.clock().instant();
    }

    private TrackedTrip track(Trip trip) {
        boolean tooEarly = now().isBefore(trip.scheduledDeparture().minus(FOLLOW_BEFORE_BOARDING));
        if (trip.stage() == TripStage.COMPLETED || tooEarly) {
            return new TrackedTrip(trip, null);
        }
        Optional<TripProgress> progress = progress(trip);
        if (progress.isEmpty()) {
            return new TrackedTrip(trip, null);
        }
        Trip updated = trip.with(progress.get());
        if (!updated.equals(trip)) {
            repository.updateProgress(updated);
        }
        return new TrackedTrip(updated, updated.stage() == TripStage.COMPLETED ? null : progress.get());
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
