package com.traintracker.start;

import com.traintracker.domain.Journey;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainPairs;
import com.traintracker.domain.TrainType;
import com.traintracker.tracking.PositionEstimator;
import com.traintracker.tracking.TrainDataProvider;
import com.traintracker.tracking.TrainPosition;
import com.traintracker.tracking.TrainStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Warns that a train will probably start late, because the coaches it needs are still on their way.
 *
 * <p>No source says which train becomes which. The other half of the pair is a good guess when it ends where
 * this one starts, not long before. Everything shown from this must say "likely".
 */
public class LateStartService {

    /** Too early before this for a warning to mean much. */
    public static final Duration LOOK_AHEAD = Duration.ofHours(6);
    /** Cleaning, water and checks take at least this long, unless the timetable itself allows less. */
    static final Duration TURNAROUND = Duration.ofHours(1);
    /** Coaches waiting longer than this have either been swapped or can absorb any delay. */
    static final Duration LONGEST_WAIT = Duration.ofHours(18);
    private static final Duration SHORTEST_WAIT = Duration.ofMinutes(20);
    /** Every fresh look can cost a request. */
    private static final Duration CHECK_EVERY = Duration.ofMinutes(15);

    private final TrainDataProvider provider;
    private final PositionEstimator estimator = new PositionEstimator();
    private final Map<Run, Answer> answers = new ConcurrentHashMap<>();

    public LateStartService(TrainDataProvider provider) {
        this.provider = provider;
    }

    private record Run(String number, Instant start) {
    }

    private record Answer(Optional<LateStart> lateStart, Instant until) {
    }

    /** For the run in progress or, if there's none, the next one. */
    public Optional<LateStart> check(String number) {
        Instant now = provider.clock().instant();
        return provider.currentJourney(number).map(Journey::scheduledStart)
                .or(() -> provider.runs(number, now, now.plus(LOOK_AHEAD)).stream().findFirst())
                .flatMap(start -> check(number, start));
    }

    /** Empty if it's too early, or if there's no train that clearly comes in for it. */
    public Optional<LateStart> check(String number, Instant start) {
        Instant now = provider.clock().instant();
        if (now.isBefore(start.minus(LOOK_AHEAD))) {
            return Optional.empty();
        }
        answers.values().removeIf(answer -> answer.until().isBefore(now));
        return answers.computeIfAbsent(new Run(number, start),
                run -> new Answer(find(number, start, now), now.plus(CHECK_EVERY))).lateStart();
    }

    private Optional<LateStart> find(String number, Instant start, Instant now) {
        Optional<Train> train = provider.findTrain(number).filter(found -> found.type() != TrainType.SUBURBAN);
        if (train.isEmpty()) {
            return Optional.empty();
        }
        String station = train.get().origin().code();
        return TrainPairs.partnerOf(number)
                .flatMap(provider::findTrain)
                .filter(partner -> partner.destination().code().equals(station))
                .flatMap(partner -> incoming(partner, start, now));
    }

    private Optional<LateStart> incoming(Train partner, Instant start, Instant now) {
        Duration journeyTime = partner.destination().arrival();
        List<Instant> runs = provider.runs(partner.number(), start.minus(LONGEST_WAIT).minus(journeyTime),
                start.minus(SHORTEST_WAIT).minus(journeyTime));
        if (runs.isEmpty()) {
            return Optional.empty();
        }
        return provider.journey(partner.number(), runs.getLast())
                // Without a single report there's nothing to warn about.
                .filter(journey -> journey.latest() != null)
                .map(journey -> describe(partner, estimator.estimate(journey, now), start));
    }

    private static LateStart describe(Train partner, TrainPosition position, Instant start) {
        TrainPosition.StopTime end = position.stops().getLast();
        Duration planned = Duration.between(end.scheduledArrival(), start);
        Duration needed = planned.compareTo(TURNAROUND) < 0 ? planned : TURNAROUND;
        Instant ready = end.expectedArrival().plus(needed);
        return new LateStart(partner.number(), partner.name(), partner.type(), partner.origin().name(),
                partner.destination().name(), end.scheduledArrival(), end.expectedArrival(),
                position.status() == TrainStatus.ARRIVED,
                position.status() == TrainStatus.RUNNING ? partner.stops().get(position.nextStopIndex()).name() : null,
                position.quality(), start, ready.isAfter(start) ? ready : start);
    }
}
