import type { PositionUpdate } from '../api/trains';
import { clockTime, duration, haltLabel } from './format';

/** Close enough that people at the station should start getting ready. */
export const APPROACHING_MS = 10 * 60_000;

export interface StationLabel {
  timing: string;
  /** Platform and halt time, or null when it is too early or too uncertain to show them. */
  detail: string | null;
}

/** The station the train is at, or is heading for. */
export function currentStop(update: PositionUpdate): number {
  if (update.status === 'NOT_STARTED') return 0;
  return update.status === 'AT_STATION' ? update.nextStopIndex - 1 : update.nextStopIndex;
}

/** @param chosen true if somebody tapped this station, so they want the details however far away it is */
export function stationLabel(update: PositionUpdate, index: number, chosen: boolean): StationLabel {
  const stop = update.stops[index]!;
  const current = currentStop(update);
  const unsure = update.quality === 'STALE';
  const platform = stop.platform && !unsure ? `Expected platform ${stop.platform}` : null;
  const halt = haltLabel(stop);
  const detail = [platform, halt && `${halt} stop`].filter(Boolean).join(' · ') || null;

  if (index === current) {
    if (update.status === 'ARRIVED') return { timing: `Arrived ${clockTime(stop.expectedArrival)}`, detail: null };
    if (update.status === 'AT_STATION' || update.status === 'NOT_STARTED') {
      return { timing: `Leaves ${unsure ? 'about ' : ''}${clockTime(stop.expectedDeparture)}`, detail: platform };
    }
  }
  if (index < current || update.status === 'ARRIVED') return { timing: 'Already passed', detail: null };

  const wait = stop.expectedArrival - update.asOf;
  const timing = `in ${unsure ? 'about ' : ''}${duration(wait)}`;
  return { timing, detail: chosen || wait <= APPROACHING_MS ? detail : null };
}
