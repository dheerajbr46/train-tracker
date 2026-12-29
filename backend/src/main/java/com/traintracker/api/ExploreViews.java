package com.traintracker.api;

import com.traintracker.domain.Disruption;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Snapshot;
import com.traintracker.domain.TrainType;
import com.traintracker.explore.ExploreService.ClassFare;
import com.traintracker.explore.ExploreService.DirectoryEntry;
import com.traintracker.explore.ExploreService.DirectoryPage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/** How the explore answers look as JSON. */
public final class ExploreViews {

    private ExploreViews() {
    }

    /**
     * @param nextStation  null if the train isn't running now
     * @param fromRupees   typical price of the cheapest ticket for the whole route, or null
     */
    public record DirectoryTrain(String number, String name, TrainType type, String from, String to, Double km,
                                 Integer minutes, boolean running, String nextStation, Integer fromRupees) {

        static DirectoryTrain of(DirectoryEntry entry) {
            var train = entry.train();
            return new DirectoryTrain(train.number(), train.name(), train.type(), train.from(), train.to(), train.km(),
                    train.minutes(), entry.running() != null,
                    entry.running() == null ? null : entry.running().nextStation(), orNull(entry.cheapest()));
        }
    }

    public record Directory(int total, int pageSize, List<DirectoryTrain> trains) {

        public static Directory of(DirectoryPage page, int pageSize) {
            return new Directory(page.total(), pageSize, page.trains().stream().map(DirectoryTrain::of).toList());
        }
    }

    public record DisruptionView(String number, String name, TrainType type, String from, String to, String startDate,
                                 Disruption.Kind kind, String message) {

        public static DisruptionView of(Disruption d) {
            return new DisruptionView(d.number(), d.name(), d.type(), d.from(), d.to(),
                    d.startDate() == null ? null : d.startDate().toString(), d.kind(), d.message());
        }
    }

    /** @param rupees typical price, or null if there's nothing to base one on */
    public record FareView(String code, String label, Integer rupees) {

        public static FareView of(ClassFare fare) {
            return new FareView(fare.travelClass().code(), fare.travelClass().label(), orNull(fare.estimate()));
        }
    }

    public record ReplayTrain(String number, String name, TrainType type) {
    }

    /** @param positions index into the list of trains, latitude, longitude, and so on for each train */
    public record ReplayFrame(long at, double[] positions) {
    }

    /** A day of positions, kept small: each train is described once and its positions are bare numbers. */
    public record Replay(List<ReplayTrain> trains, List<ReplayFrame> frames) {

        public static Replay of(List<Snapshot> snapshots) {
            Map<String, Integer> indexes = new LinkedHashMap<>();
            List<ReplayTrain> trains = new ArrayList<>();
            List<ReplayFrame> frames = new ArrayList<>();
            for (Snapshot snapshot : snapshots) {
                double[] positions = new double[snapshot.trains().size() * 3];
                int i = 0;
                for (MapTrain train : snapshot.trains()) {
                    positions[i++] = indexes.computeIfAbsent(train.number(), number -> {
                        trains.add(new ReplayTrain(number, train.name(), train.type()));
                        return trains.size() - 1;
                    });
                    positions[i++] = rounded(train.location().lat());
                    positions[i++] = rounded(train.location().lng());
                }
                frames.add(new ReplayFrame(snapshot.at().toEpochMilli(), positions));
            }
            return new Replay(trains, frames);
        }

        /** To about 100 m, which is far less than a pixel when the whole country is in view. */
        private static double rounded(double degrees) {
            return Math.round(degrees * 1000) / 1000.0;
        }
    }

    private static Integer orNull(OptionalInt value) {
        return value.isPresent() ? value.getAsInt() : null;
    }
}
