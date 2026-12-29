package com.traintracker.api;

import com.traintracker.api.StationViews.Board;
import com.traintracker.api.StationViews.BoardTrain;
import com.traintracker.api.StationViews.OptionView;
import com.traintracker.api.StationViews.Options;
import com.traintracker.domain.Station;
import com.traintracker.stations.StationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

/** What's happening at a station, and how to get from one to another. */
@RestController
@RequestMapping("/api/stations")
public class StationController {

    private final StationService stations;

    public StationController(StationService stations) {
        this.stations = stations;
    }

    @GetMapping
    public List<Station> search(@RequestParam("q") String query) {
        return stations.search(query);
    }

    @GetMapping("/{code}/board")
    public Board board(@PathVariable("code") String code) {
        Station station = stations.find(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such station"));
        return new Board(station, stations.now().toEpochMilli(),
                stations.board(code).stream().map(BoardTrain::of).toList());
    }

    /** Trains that go from one station to another. {@code around} is when the traveller wanted to leave, or now. */
    @GetMapping("/{from}/trains-to/{to}")
    public Options trainsTo(@PathVariable("from") String from, @PathVariable("to") String to,
                            @RequestParam(name = "around", required = false) Long around) {
        return new Options(stations.now().toEpochMilli(),
                stations.trainsBetween(from, to, around == null ? stations.now() : Instant.ofEpochMilli(around)).stream().map(OptionView::of).toList());
    }
}
