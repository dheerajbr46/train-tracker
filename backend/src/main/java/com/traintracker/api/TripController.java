package com.traintracker.api;

import com.traintracker.alerts.AlertRepository;
import com.traintracker.trips.TripService;
import com.traintracker.trips.TripService.TrackedTrip;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Saved trips. There are no accounts yet: each browser makes up a long random key and sends it with every
 * request, and only that key can see or delete the trips saved with it.
 */
@RestController
@RequestMapping("/api/trips")
public class TripController {

    static final String KEY_HEADER = "X-Traveller-Key";

    private final TripService trips;
    private final AlertRepository alerts;

    public TripController(TripService trips, AlertRepository alerts) {
        this.trips = trips;
        this.alerts = alerts;
    }

    public record NewTrip(String trainNumber, long runStart, String boarding, String destination) {
    }

    /** @param asOf the server's clock, which runs ahead of real time for demo trains */
    public record Trips(long asOf, List<TripView> trips) {
    }

    public record DepartureView(long runStart, long scheduledDeparture) {
    }

    @GetMapping
    public Trips list(@RequestHeader(KEY_HEADER) String key) {
        String owner = TravellerKey.hash(key);
        return new Trips(trips.now().toEpochMilli(), trips.trips(owner).stream()
                .map(trip -> TripView.of(trip, alerts.findByTrip(trip.trip().id()))).toList());
    }

    @GetMapping("/departures")
    public List<DepartureView> departures(@RequestParam("train") String train, @RequestParam("from") String station) {
        return trips.departures(train, station).stream()
                .map(run -> new DepartureView(run.runStart().toEpochMilli(), run.scheduledDeparture().toEpochMilli()))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TripView add(@RequestHeader(KEY_HEADER) String key, @RequestBody NewTrip trip) {
        return TripView.of(new TrackedTrip(trips.add(TravellerKey.hash(key), trip.trainNumber(),
                Instant.ofEpochMilli(trip.runStart()), trip.boarding(), trip.destination()), null, null, null), List.of());
    }

    /** @param minutes how long before the train to be told to set off, or null for never */
    public record Reminder(Integer minutes) {
    }

    @PutMapping("/{id}/reminder")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remind(@RequestHeader(KEY_HEADER) String key, @PathVariable("id") UUID id, @RequestBody Reminder reminder) {
        requireOwned(trips.remindBefore(TravellerKey.hash(key), id, reminder.minutes()));
    }

    public record ShareLink(String token) {
    }

    @PutMapping("/{id}/share")
    public ShareLink share(@RequestHeader(KEY_HEADER) String key, @PathVariable("id") UUID id) {
        String token = TravellerKey.shareToken(key, id);
        requireOwned(trips.share(TravellerKey.hash(key), id, TravellerKey.sha256(token)));
        return new ShareLink(token);
    }

    @DeleteMapping("/{id}/share")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void stopSharing(@RequestHeader(KEY_HEADER) String key, @PathVariable("id") UUID id) {
        requireOwned(trips.share(TravellerKey.hash(key), id, null));
    }

    /** For whoever has the link. Shows the trip, but nothing that only concerns its owner. */
    @GetMapping("/shared/{token}")
    public Trips shared(@PathVariable("token") String token) {
        return new Trips(trips.now().toEpochMilli(), trips.shared(TravellerKey.sha256(token))
                .map(trip -> List.of(TripView.of(trip, List.of())))
                .orElseThrow(TripController::noSuchTrip));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@RequestHeader(KEY_HEADER) String key, @PathVariable("id") UUID id) {
        requireOwned(trips.remove(TravellerKey.hash(key), id));
    }

    private static void requireOwned(boolean owned) {
        if (!owned) {
            throw noSuchTrip();
        }
    }

    private static ResponseStatusException noSuchTrip() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No such trip");
    }
}
