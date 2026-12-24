package com.traintracker.api;

import com.traintracker.tracking.TrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pushes positions to everyone watching a train. Each watched train is calculated once per tick however
 * many people are watching, and trains nobody is watching cost nothing.
 */
@Component
public class LiveUpdates {

    private static final Logger log = LoggerFactory.getLogger(LiveUpdates.class);
    /** Browsers reconnect by themselves, so ending old streams just clears out abandoned ones. */
    private static final Duration STREAM_LIFETIME = Duration.ofMinutes(30);

    private final Map<String, Set<SseEmitter>> watchers = new ConcurrentHashMap<>();
    private final TrackingService tracking;

    public LiveUpdates(TrackingService tracking) {
        this.tracking = tracking;
    }

    public SseEmitter subscribe(String trainNumber) {
        SseEmitter emitter = new SseEmitter(STREAM_LIFETIME.toMillis());
        emitter.onCompletion(() -> remove(trainNumber, emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> remove(trainNumber, emitter));

        currentUpdate(trainNumber, emitter);
        watchers.compute(trainNumber, (number, existing) -> {
            Set<SseEmitter> emitters = existing == null ? ConcurrentHashMap.newKeySet() : existing;
            emitters.add(emitter);
            return emitters;
        });
        return emitter;
    }

    @Scheduled(fixedRateString = "${tracker.push-interval}")
    void push() {
        watchers.forEach((number, emitters) -> {
            try {
                tracking.currentPosition(number)
                        .map(position -> PositionUpdate.of(position, tracking.clockRate()))
                        .ifPresent(update -> emitters.forEach(emitter -> send(number, emitter, update)));
            } catch (RuntimeException e) {
                // One failing train must not stop updates for the others.
                log.warn("Could not update train {}", number, e);
            }
        });
    }

    private void currentUpdate(String number, SseEmitter emitter) {
        tracking.currentPosition(number)
                .map(position -> PositionUpdate.of(position, tracking.clockRate()))
                .ifPresent(update -> send(number, emitter, update));
    }

    private void send(String number, SseEmitter emitter, PositionUpdate update) {
        try {
            emitter.send(update);
        } catch (IOException | IllegalStateException e) {
            // The viewer has gone; this is normal.
            remove(number, emitter);
        }
    }

    private void remove(String number, SseEmitter emitter) {
        watchers.computeIfPresent(number, (key, emitters) -> {
            emitters.remove(emitter);
            return emitters.isEmpty() ? null : emitters;
        });
    }
}
