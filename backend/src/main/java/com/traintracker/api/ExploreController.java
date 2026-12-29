package com.traintracker.api;

import com.traintracker.api.ExploreViews.Directory;
import com.traintracker.api.ExploreViews.DisruptionView;
import com.traintracker.api.ExploreViews.FareView;
import com.traintracker.api.ExploreViews.Replay;
import com.traintracker.domain.TrainType;
import com.traintracker.domain.TravelClass;
import com.traintracker.explore.ExploreService;
import com.traintracker.explore.ExploreService.Overview;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/explore")
public class ExploreController {

    private final ExploreService explore;

    public ExploreController(ExploreService explore) {
        this.explore = explore;
    }

    @GetMapping("/overview")
    public Overview overview() {
        return explore.overview();
    }

    @GetMapping("/trains")
    public Directory trains(@RequestParam(name = "type", defaultValue = "") Set<TrainType> types,
                            @RequestParam(name = "running", defaultValue = "false") boolean runningOnly,
                            @RequestParam(name = "page", defaultValue = "0") int page) {
        return Directory.of(explore.directory(types, runningOnly, Math.max(0, page)), ExploreService.PAGE_SIZE);
    }

    @GetMapping("/disruptions")
    public List<DisruptionView> disruptions() {
        return explore.disruptions().stream().map(DisruptionView::of).toList();
    }

    @GetMapping("/replay")
    public Replay replay() {
        return Replay.of(explore.replay());
    }

    /** Typical prices. */
    @GetMapping("/fares/{number}")
    public List<FareView> fares(@PathVariable("number") String number, @RequestParam("from") String from,
                                @RequestParam("to") String to) {
        return explore.fares(number, from, to)
                .map(fares -> fares.stream().map(FareView::of).toList())
                .orElseThrow(ExploreController::notFound);
    }

    /** The real price for the next departure, if the source has it. */
    @GetMapping("/fares/{number}/{class}")
    public ExactFareView exactFare(@PathVariable("number") String number, @PathVariable("class") String classCode,
                                   @RequestParam("from") String from, @RequestParam("to") String to) {
        TravelClass travelClass;
        try {
            travelClass = TravelClass.ofCode(classCode);
        } catch (IllegalArgumentException e) {
            throw notFound();
        }
        return explore.exactFare(number, from, to, travelClass)
                .map(fare -> new ExactFareView(fare.rupees(), fare.date().toString()))
                .orElseThrow(ExploreController::notFound);
    }

    public record ExactFareView(int rupees, String date) {
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
