package com.traintracker.tracking;

import com.traintracker.domain.MapTrain;

import java.util.List;

/**
 * What to draw on the map.
 *
 * @param total how many trains are in the area, which can be more than are listed
 */
public record MapView(List<MapTrain> trains, int total) {
}
