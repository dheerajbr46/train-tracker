import type { PositionUpdate, TrainDetails } from '../api/trains';
import { delayLabel, trustLabel } from './format';
import { currentStop } from './stationLabel';

export interface TrainFacts {
  movement: string;
  delay: { text: string; late: boolean };
  trust: string | null;
}

/** The few things worth knowing at a glance about a train. */
export function trainFacts(stops: Pick<TrainDetails['stops'][number], 'name'>[], update: PositionUpdate): TrainFacts {
  const station = stops[currentStop(update)]!.name;
  const movement = {
    // The speed comes from the timetable, not a speedometer, hence "about".
    RUNNING: `About ${Math.round(update.speedKmph)} km/h`,
    AT_STATION: `Standing at ${station}`,
    NOT_STARTED: `Waiting to leave ${station}`,
    ARRIVED: `Arrived at ${station}`,
  }[update.status];
  return {
    movement,
    delay: delayLabel(update.delayMs),
    trust: update.status === 'ARRIVED' ? null : trustLabel(update),
  };
}
