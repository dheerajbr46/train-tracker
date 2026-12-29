package com.traintracker.fares;

import com.traintracker.domain.TrainType;
import com.traintracker.domain.TravelClass;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import static com.traintracker.domain.TravelClass.A1;
import static com.traintracker.domain.TravelClass.A2;
import static com.traintracker.domain.TravelClass.A3;
import static com.traintracker.domain.TravelClass.A3E;
import static com.traintracker.domain.TravelClass.CC;
import static com.traintracker.domain.TravelClass.EC;
import static com.traintracker.domain.TravelClass.GN;
import static com.traintracker.domain.TravelClass.S2;
import static com.traintracker.domain.TravelClass.SL;

/**
 * Typical price of a ticket for one adult, from the distance. It draws lines between fares published for real
 * journeys in 2026, so it is a guide and never the price to pay. Kinds of train without a published fare to
 * go by get no estimate. The sources are listed in docs/fares.md.
 */
public final class FareEstimator {

    private record Point(double km, double rupees) {
    }

    /** Superfast trains, charges and tax included. Fares don't drop below the first point. */
    private static final Map<TravelClass, List<Point>> SUPERFAST = new EnumMap<>(Map.of(
            GN, List.of(new Point(50, 30), new Point(221, 92), new Point(410, 149), new Point(1683, 375)),
            S2, List.of(new Point(50, 65), new Point(221, 125), new Point(410, 182), new Point(1683, 408)),
            SL, List.of(new Point(200, 180), new Point(532, 360), new Point(1677, 750)),
            CC, List.of(new Point(150, 317), new Point(532, 815)),
            A3E, List.of(new Point(300, 564), new Point(532, 855), new Point(1001, 1290), new Point(1677, 1790)),
            A3, List.of(new Point(300, 564), new Point(532, 925), new Point(1001, 1390), new Point(1677, 1895)),
            A2, List.of(new Point(300, 762), new Point(532, 1285), new Point(1677, 2695)),
            A1, List.of(new Point(300, 1200), new Point(532, 2125), new Point(1677, 4530))));

    private static final Map<TravelClass, List<Point>> VANDE_BHARAT = Map.of(
            CC, List.of(new Point(150, 480), new Point(350, 895), new Point(699, 1750), new Point(994, 2590)),
            EC, List.of(new Point(150, 1000), new Point(440, 2100), new Point(769, 3340), new Point(994, 4665)));

    /** Added to the ticket on superfast trains only. */
    private static final Map<TravelClass, Integer> SUPERFAST_CHARGE =
            Map.of(GN, 15, S2, 15, SL, 30, CC, 47, A3E, 47, A3, 47, A2, 47, A1, 79);

    /** Rupees per km on the Hyderabad to Delhi Rajdhani, everything included. */
    private static final Map<TravelClass, Double> RAJDHANI_PER_KM = Map.of(A3, 2.10, A2, 2.84, A1, 3.52);

    /** Official base rate per km for at least 400 km. Tax and booking charges come on top. */
    private static final Map<TravelClass, Double> VANDE_BHARAT_SLEEPER_PER_KM = Map.of(A3, 2.40, A2, 3.10, A1, 3.80);
    private static final double VANDE_BHARAT_SLEEPER_MIN_KM = 400;
    private static final double TAX = 1.05;
    private static final double BOOKING_CHARGES = 90;

    private static final double ORDINARY_PER_KM = 0.20;

    /** Classes usually found on this kind of train. A particular train may have fewer. */
    public static List<TravelClass> usualClasses(TrainType type) {
        return switch (type) {
            case VANDE_BHARAT, SHATABDI, GATIMAAN, TEJAS -> List.of(CC, EC);
            case VANDE_BHARAT_SLEEPER, RAJDHANI, DURONTO -> List.of(A3, A2, A1);
            case AMRIT_BHARAT -> List.of(GN, SL);
            case JAN_SHATABDI, INTERCITY -> List.of(S2, CC);
            case HUMSAFAR -> List.of(SL, A3);
            case GARIB_RATH -> List.of(A3);
            case UDAY, DOUBLE_DECKER -> List.of(CC);
            case SUPERFAST, EXPRESS, SAMPARK_KRANTI, MAHAMANA, SPECIAL -> List.of(GN, SL, A3E, A3, A2, A1);
            case ANTYODAYA, PASSENGER, MEMU, DEMU, SUBURBAN -> List.of(GN);
            case NAMO_BHARAT, TOURIST, HERITAGE, OTHER -> List.of();
        };
    }

    /** Empty if there's no published fare to go by. */
    public OptionalInt estimate(TrainType type, TravelClass travelClass, double km) {
        if (km <= 0 || !usualClasses(type).contains(travelClass)) {
            return OptionalInt.empty();
        }
        return switch (type) {
            case SUPERFAST, SAMPARK_KRANTI, MAHAMANA, JAN_SHATABDI -> rounded(between(SUPERFAST.get(travelClass), km));
            case EXPRESS, INTERCITY, ANTYODAYA ->
                    rounded(between(SUPERFAST.get(travelClass), km) - SUPERFAST_CHARGE.get(travelClass));
            case VANDE_BHARAT -> rounded(between(VANDE_BHARAT.get(travelClass), km));
            case VANDE_BHARAT_SLEEPER -> rounded((VANDE_BHARAT_SLEEPER_PER_KM.get(travelClass)
                    * Math.max(km, VANDE_BHARAT_SLEEPER_MIN_KM) + BOOKING_CHARGES) * TAX);
            // Short rides on these cost more per km than the one published journey shows.
            case RAJDHANI, DURONTO -> km < 500 ? OptionalInt.empty() : rounded(RAJDHANI_PER_KM.get(travelClass) * km);
            case PASSENGER, MEMU, DEMU -> rounded(Math.max(10, ORDINARY_PER_KM * km));
            case SUBURBAN -> rounded(Math.max(5, ORDINARY_PER_KM * km));
            default -> OptionalInt.empty();
        };
    }

    /** The cheapest estimate for a journey, or empty. */
    public OptionalInt cheapest(TrainType type, double km) {
        return usualClasses(type).stream()
                .map(travelClass -> estimate(type, travelClass, km))
                .filter(OptionalInt::isPresent)
                .mapToInt(OptionalInt::getAsInt)
                .min();
    }

    private static double between(List<Point> points, double km) {
        if (km <= points.getFirst().km()) {
            return points.getFirst().rupees();
        }
        int next = 1;
        while (next < points.size() - 1 && points.get(next).km() < km) {
            next++;
        }
        Point a = points.get(next - 1);
        Point b = points.get(next);
        return a.rupees() + (km - a.km()) / (b.km() - a.km()) * (b.rupees() - a.rupees());
    }

    /** To what the estimate can bear, so it doesn't look exact. */
    private static OptionalInt rounded(double rupees) {
        int step = rupees < 200 ? 5 : rupees < 1000 ? 10 : 50;
        return OptionalInt.of((int) Math.max(5, Math.round(rupees / step) * step));
    }
}
