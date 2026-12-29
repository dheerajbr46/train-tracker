package com.traintracker;

import com.traintracker.explore.ExploreService;
import com.traintracker.fares.FareEstimator;
import com.traintracker.railradar.RailRadarClient;
import com.traintracker.railradar.RailRadarTrainDataProvider;
import com.traintracker.simulation.SimulatedTrainDataProvider;
import com.traintracker.tracking.PositionEstimator;
import com.traintracker.tracking.RefreshPolicy;
import com.traintracker.tracking.TrackingService;
import com.traintracker.tracking.TrainDataProvider;
import com.traintracker.trips.TripRepository;
import com.traintracker.trips.TripService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Wires the plain-Java core into Spring and picks the data source. */
@Configuration(proxyBeanMethods = false)
public class TrackingConfiguration {

    @Bean
    TrainDataProvider trainDataProvider(TrackerProperties properties) {
        return switch (properties.source()) {
            case DEMO -> new SimulatedTrainDataProvider(Clock.systemUTC(), properties.simulation().clockRate());
            case RAILRADAR -> railRadar(properties.railradar());
        };
    }

    @Bean
    TrackingService trackingService(TrainDataProvider provider) {
        return new TrackingService(provider, new PositionEstimator());
    }

    @Bean
    ExploreService exploreService(TrainDataProvider provider) {
        return new ExploreService(provider, new FareEstimator());
    }

    @Bean
    TripService tripService(TrainDataProvider provider, TripRepository repository) {
        return new TripService(provider, repository);
    }

    private static TrainDataProvider railRadar(TrackerProperties.RailRadar settings) {
        if (settings.apiKey() == null || settings.apiKey().isBlank()) {
            throw new IllegalStateException("Set RAILRADAR_API_KEY to use the RailRadar source");
        }
        TrackerProperties.TrainRefresh refresh = settings.trainRefresh();
        return new RailRadarTrainDataProvider(new RailRadarClient(settings.baseUrl(), settings.apiKey()),
                settings.mapRefreshEvery(),
                new RefreshPolicy(refresh.nearStation(), refresh.normal(), refresh.farFromStation()),
                Clock.systemUTC(), Thread::startVirtualThread);
    }
}
