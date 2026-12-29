package com.traintracker.tracking;

import com.traintracker.domain.BoardEntry;
import com.traintracker.domain.Connection;
import com.traintracker.domain.Disruption;
import com.traintracker.domain.Journey;
import com.traintracker.domain.MapTrain;
import com.traintracker.domain.Snapshot;
import com.traintracker.domain.Station;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainListing;
import com.traintracker.domain.TravelClass;
import com.traintracker.domain.UsualDelays;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * The only door through which train data enters the app. To use a real source, implement this
 * interface; nothing else has to change.
 */
public interface TrainDataProvider {

    /** Every train in the timetable, running or not. */
    List<TrainListing> allTrains();

    /** Trains matching a number, name or, where the source allows it, station. Best matches first. */
    List<TrainListing> search(String query, int limit);

    Optional<Train> findTrain(String number);

    /**
     * The run currently in progress, with its latest report. Empty if the source knows of none.
     * Called every couple of seconds for each watched train, so it must answer from a cache.
     */
    Optional<Journey> currentJourney(String number);

    /** One particular run, identified by when it leaves its first station. Like the above, but for any day. */
    Optional<Journey> journey(String number, Instant runStart);

    /** When a train is due to leave its first station, for every run in this period, soonest first. */
    List<Instant> runs(String number, Instant from, Instant to);

    /** Every train running now. Positions may be rougher than those from {@link #currentJourney}. */
    List<MapTrain> runningTrains();

    /** Where the trains were over the last day, oldest first, as far back as is known. */
    List<Snapshot> recentSnapshots();

    /**
     * Runs that are cancelled or changed, around today.
     *
     * @param maxAge how old the answer may be. The longer, the fewer requests it costs.
     */
    List<Disruption> disruptions(Duration maxAge);

    /** Every station. */
    List<Station> stations();

    /** Trains at a station around now. */
    List<BoardEntry> stationBoard(String code);

    /** Trains from one station to another that leave in the day after this moment, and some around it. */
    List<Connection> trainsBetween(String from, String to, Instant after);

    /** How late a train usually is, or empty if the source has no history for it. */
    Optional<UsualDelays> usualDelays(String number);

    /** The real price of one adult's ticket in rupees, or empty if the source has none. */
    default Optional<Integer> fare(String number, String from, String to, TravelClass travelClass, LocalDate date) {
        return Optional.empty();
    }

    /** The clock this source's timestamps are on. A real source uses the system clock. */
    default Clock clock() {
        return Clock.systemUTC();
    }

    /** How fast {@link #clock()} runs compared with real time. */
    default double clockRate() {
        return 1;
    }

    /** True if positions are made up. The UI labels them so nobody relies on them. */
    default boolean simulated() {
        return false;
    }
}
