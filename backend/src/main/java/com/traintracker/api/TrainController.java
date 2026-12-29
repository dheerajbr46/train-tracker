package com.traintracker.api;

import com.traintracker.domain.Area;
import com.traintracker.domain.TrainType;
import com.traintracker.domain.UsualDelays;
import com.traintracker.start.LateStartService;
import com.traintracker.tracking.MapView;
import com.traintracker.tracking.TrackingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/trains")
public class TrainController {

    private final TrackingService tracking;
    private final LiveUpdates liveUpdates;
    private final LateStartService lateStarts;

    public TrainController(TrackingService tracking, LiveUpdates liveUpdates, LateStartService lateStarts) {
        this.lateStarts = lateStarts;
        this.tracking = tracking;
        this.liveUpdates = liveUpdates;
    }

    @GetMapping
    public List<TrainSummary> search(@RequestParam(name = "q", defaultValue = "") String query) {
        return tracking.search(query).stream().map(TrainSummary::of).toList();
    }

    /** Trains in the visible part of the map, of every kind unless some are asked for. */
    @GetMapping("/map")
    public MapView map(@RequestParam("south") double south, @RequestParam("west") double west,
                       @RequestParam("north") double north, @RequestParam("east") double east,
                       @RequestParam(name = "type", defaultValue = "") Set<TrainType> types) {
        return tracking.trainsIn(new Area(south, west, north, east), types);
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

    /** The train that likely becomes this one, for the run in progress or the next one. */
    @GetMapping("/{number}/incoming")
    public LateStartView incoming(@PathVariable("number") String number) {
        return lateStarts.check(number).map(LateStartView::of).orElseThrow(TrainController::notFound);
    }

    @GetMapping("/{number}/usual-delays")
    public UsualDelays usualDelays(@PathVariable("number") String number) {
        return tracking.usualDelays(number).orElseThrow(TrainController::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No such train");
    }
}
