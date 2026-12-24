package com.traintracker.api;

import com.traintracker.trips.InvalidTripException;
import com.traintracker.trips.TripService;
import com.traintracker.trips.TripService.TrackedTrip;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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

    private static final String KEY_HEADER = "X-Traveller-Key";

    private final TripService trips;

    public TripController(TripService trips) {
        this.trips = trips;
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
        return new Trips(trips.now().toEpochMilli(), trips.trips(owner).stream().map(TripView::of).toList());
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
                Instant.ofEpochMilli(trip.runStart()), trip.boarding(), trip.destination()), null));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@RequestHeader(KEY_HEADER) String key, @PathVariable("id") UUID id) {
        if (!trips.remove(TravellerKey.hash(key), id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No such trip");
        }
    }

    @ExceptionHandler(InvalidTripException.class)
    ProblemDetail invalid(InvalidTripException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
