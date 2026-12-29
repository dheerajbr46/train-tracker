package com.traintracker;

import com.traintracker.alerts.AlertRepository;
import com.traintracker.alerts.AlertService;
import com.traintracker.explore.ExploreService;
import com.traintracker.fares.FareEstimator;
import com.traintracker.push.PushRepository;
import com.traintracker.push.PushService;
import com.traintracker.railradar.RailRadarClient;
import com.traintracker.railradar.RailRadarTrainDataProvider;
import com.traintracker.simulation.SimulatedTrainDataProvider;
import com.traintracker.start.LateStartService;
import com.traintracker.stations.StationService;
import com.traintracker.tracking.PositionEstimator;
import com.traintracker.tracking.RefreshPolicy;
import com.traintracker.tracking.TrackingService;
import com.traintracker.tracking.TrainDataProvider;
import com.traintracker.trips.TripRepository;
import com.traintracker.trips.TripService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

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
    LateStartService lateStartService(TrainDataProvider provider) {
        return new LateStartService(provider);
    }

    @Bean
    StationService stationService(TrainDataProvider provider) {
        return new StationService(provider, new FareEstimator());
    }

    @Bean
    TripService tripService(TrainDataProvider provider, TripRepository repository, LateStartService lateStarts) {
        return new TripService(provider, repository, lateStarts);
    }

    @Bean
    PushService pushService(PushRepository repository, TrackerProperties properties) {
        // Redirects are not followed, so an allowed address can't lead to another one.
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        return new PushService(repository, http, properties.push().contact(), Thread::startVirtualThread);
    }

    @Bean
    AlertService alertService(TripService trips, AlertRepository repository, PushService push) {
        return new AlertService(trips, repository, push);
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
