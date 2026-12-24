package com.traintracker.api;

import com.traintracker.domain.Area;
import com.traintracker.tracking.DataSourceException;
import com.traintracker.tracking.MapView;
import com.traintracker.tracking.TrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping("/api/trains")
public class TrainController {

    private static final Logger log = LoggerFactory.getLogger(TrainController.class);

    private final TrackingService tracking;
    private final LiveUpdates liveUpdates;

    public TrainController(TrackingService tracking, LiveUpdates liveUpdates) {
        this.tracking = tracking;
        this.liveUpdates = liveUpdates;
    }

    @GetMapping
    public List<TrainSummary> search(@RequestParam(name = "q", defaultValue = "") String query) {
        return tracking.search(query).stream().map(TrainSummary::of).toList();
    }

    /** Trains in the visible part of the map. */
    @GetMapping("/map")
    public MapView map(@RequestParam("south") double south, @RequestParam("west") double west,
                       @RequestParam("north") double north, @RequestParam("east") double east) {
        return tracking.trainsIn(new Area(south, west, north, east));
    }

    @GetMapping("/{number}")
    public TrainDetails details(@PathVariable("number") String number) {
        return tracking.findTrain(number)
                .map(train -> TrainDetails.of(train, tracking.simulated()))
                .orElseThrow(TrainController::notFound);
    }

    @GetMapping(path = "/{number}/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter live(@PathVariable("number") String number) {
        tracking.findTrain(number).orElseThrow(TrainController::notFound);
        return liveUpdates.subscribe(number);
    }

    @ExceptionHandler(DataSourceException.class)
    ProblemDetail sourceUnavailable(DataSourceException e) {
        log.warn("Train data source failed", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Train data is unavailable right now");
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No such train");
    }
}
