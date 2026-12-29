package com.traintracker.explore;

import com.traintracker.domain.Disruption;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Snapshot;
import com.traintracker.domain.Stop;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainListing;
import com.traintracker.domain.TrainType;
import com.traintracker.domain.TravelClass;
import com.traintracker.fares.FareEstimator;
import com.traintracker.tracking.TrainDataProvider;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The whole country at once: every train, what's running, what's cancelled, and what tickets cost. */
public class ExploreService {

    public static final int PAGE_SIZE = 40;
    private static final Duration DISRUPTIONS_MAX_AGE = Duration.ofMinutes(30);
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final TrainDataProvider provider;
    private final FareEstimator fares;

    public ExploreService(TrainDataProvider provider, FareEstimator fares) {
        this.provider = provider;
        this.fares = fares;
    }

    public record TypeCount(TrainType type, int running, int total) {
    }

    public record Overview(int running, int total, List<TypeCount> types) {
    }

    /** @param running null if the train isn't running now */
    public record DirectoryEntry(TrainListing train, MapTrain running, OptionalInt cheapest) {
    }

    /** @param total how many trains match, on all pages */
    public record DirectoryPage(int total, List<DirectoryEntry> trains) {
    }

    /** @param estimate empty if there's nothing to base one on */
    public record ClassFare(TravelClass travelClass, OptionalInt estimate) {
    }

    /** @param date the day the train leaves the boarding station */
    public record ExactFare(int rupees, LocalDate date) {
    }

    public Overview overview() {
        Map<TrainType, Integer> running = count(provider.runningTrains(), MapTrain::type);
        Map<TrainType, Integer> all = count(provider.allTrains(), TrainListing::type);
        List<TypeCount> types = Arrays.stream(TrainType.values())
                .map(type -> new TypeCount(type, running.getOrDefault(type, 0), all.getOrDefault(type, 0)))
                .filter(count -> count.running() > 0 || count.total() > 0)
                .toList();
        return new Overview(types.stream().mapToInt(TypeCount::running).sum(),
                types.stream().mapToInt(TypeCount::total).sum(), types);
    }

    private static <T> Map<TrainType, Integer> count(List<T> trains, Function<T, TrainType> type) {
        Map<TrainType, Integer> counts = new EnumMap<>(TrainType.class);
        trains.forEach(train -> counts.merge(type.apply(train), 1, Integer::sum));
        return counts;
    }

    /** @param types only these kinds, or all if empty */
    public DirectoryPage directory(Set<TrainType> types, boolean runningOnly, int page) {
        Map<String, MapTrain> running = provider.runningTrains().stream()
                .collect(Collectors.toMap(MapTrain::number, Function.identity(), (a, b) -> a));
        List<TrainListing> matching = provider.allTrains().stream()
                .filter(train -> types.isEmpty() || types.contains(train.type()))
                .filter(train -> !runningOnly || running.containsKey(train.number()))
                .sorted(Comparator.comparing(TrainListing::type).thenComparing(TrainListing::number))
                .toList();
        List<DirectoryEntry> entries = matching.stream()
                .skip((long) page * PAGE_SIZE)
                .limit(PAGE_SIZE)
                .map(train -> new DirectoryEntry(train, running.get(train.number()),
                        train.km() == null ? OptionalInt.empty() : fares.cheapest(train.type(), train.km())))
                .toList();
        return new DirectoryPage(matching.size(), entries);
    }

    public List<Disruption> disruptions() {
        return provider.disruptions(DISRUPTIONS_MAX_AGE).stream()
                .sorted(Comparator.comparing(Disruption::kind)
                        .thenComparing(Disruption::startDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Disruption::number))
                .toList();
    }

    public List<Snapshot> replay() {
        return provider.recentSnapshots();
    }

    /** Typical fares for part of a train's route. Empty if there's no such train or stretch. */
    public Optional<List<ClassFare>> fares(String number, String from, String to) {
        return stretch(number, from, to).map(stretch -> {
            List<ClassFare> result = new ArrayList<>();
            for (TravelClass travelClass : FareEstimator.usualClasses(stretch.train().type())) {
                result.add(new ClassFare(travelClass, fares.estimate(stretch.train().type(), travelClass, stretch.km())));
            }
            return result;
        });
    }

    /** The fare for the train's next departure, asked from the source. Empty if it can't say. */
    public Optional<ExactFare> exactFare(String number, String from, String to, TravelClass travelClass) {
        return stretch(number, from, to).flatMap(stretch -> {
            Instant now = provider.clock().instant();
            Instant earliest = now.minus(stretch.boarding().departure());
            // Trains run at least once a week.
            return provider.runs(number, earliest, earliest.plusSeconds(8 * 24 * 3600)).stream().findFirst()
                    .map(start -> LocalDate.ofInstant(start.plus(stretch.boarding().departure()), INDIA))
                    .flatMap(date -> provider.fare(number, from, to, travelClass, date)
                            .map(rupees -> new ExactFare(rupees, date)));
        });
    }

    private record Stretch(Train train, Stop boarding, double km) {
    }

    private Optional<Stretch> stretch(String number, String from, String to) {
        return provider.findTrain(number).flatMap(train -> {
            Optional<Stop> boarding = stop(train, from);
            Optional<Stop> destination = stop(train, to);
            if (boarding.isEmpty() || destination.isEmpty() || destination.get().km() <= boarding.get().km()) {
                return Optional.empty();
            }
            return Optional.of(new Stretch(train, boarding.get(), destination.get().km() - boarding.get().km()));
        });
    }

    private static Optional<Stop> stop(Train train, String code) {
        return train.stops().stream().filter(stop -> stop.code().equals(code)).findFirst();
    }
}
