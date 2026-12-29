package com.traintracker.fares;

import com.traintracker.domain.TrainType;
import com.traintracker.domain.TravelClass;
import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FareEstimatorTest {

    private final FareEstimator fares = new FareEstimator();

    @Test
    void matchesThePublishedFaresItIsBuiltFrom() {
        // Secunderabad to New Delhi, December 2026.
        assertEquals(OptionalInt.of(750), fares.estimate(TrainType.SUPERFAST, TravelClass.SL, 1677));
        assertEquals(OptionalInt.of(1900), fares.estimate(TrainType.SUPERFAST, TravelClass.A3, 1677));
        assertEquals(OptionalInt.of(4550), fares.estimate(TrainType.SUPERFAST, TravelClass.A1, 1677));
        assertEquals(OptionalInt.of(3500), fares.estimate(TrainType.RAJDHANI, TravelClass.A3, 1677));
    }

    @Test
    void neverCostsLessToGoFurther() {
        for (TrainType type : TrainType.values()) {
            for (TravelClass travelClass : FareEstimator.usualClasses(type)) {
                int previous = 0;
                for (int km = 10; km < 4000; km += 10) {
                    int fare = fares.estimate(type, travelClass, km).orElse(0);
                    assertTrue(fare >= previous, type + " " + travelClass + " at " + km + " km");
                    previous = fare;
                }
            }
        }
    }

    @Test
    void neverCostsMoreInACheaperClass() {
        for (int km = 300; km < 4000; km += 10) {
            int previous = 0;
            for (TravelClass travelClass : FareEstimator.usualClasses(TrainType.SUPERFAST)) {
                int fare = fares.estimate(TrainType.SUPERFAST, travelClass, km).orElseThrow();
                assertTrue(fare >= previous, travelClass + " at " + km + " km");
                previous = fare;
            }
        }
    }

    @Test
    void saysNothingWithoutAPublishedFareToGoBy() {
        assertTrue(fares.estimate(TrainType.SHATABDI, TravelClass.CC, 500).isEmpty());
        assertTrue(fares.estimate(TrainType.SUPERFAST, TravelClass.EC, 500).isEmpty());
        assertTrue(fares.cheapest(TrainType.TOURIST, 500).isEmpty());
    }
}
