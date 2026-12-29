import type { Trip } from '../api/trips';
import { clockTime, duration } from '../tracking/format';

const MINUTE = 60_000;
const HOUR = 60 * MINUTE;
const DAY = 24 * HOUR;

const dateFormat = new Intl.DateTimeFormat('en-IN', { weekday: 'short', day: 'numeric', month: 'short', timeZone: 'Asia/Kolkata' });

export const tripDate = (epochMs: number) => dateFormat.format(epochMs);

export interface TripText {
  /** What matters most right now. */
  headline: string;
  detail: string | null;
}

export function tripText(trip: Trip, now: number): TripText {
  const { stage, live, boarding, destination } = trip;
  if (stage === 'CANCELLED' || trip.change?.kind === 'CANCELLED') {
    return { headline: 'This train is cancelled', detail: trip.change?.message ?? null };
  }
  const about = live?.quality === 'STALE' ? 'about ' : '';
  const until = (time: number) => (time - now < MINUTE ? 'now' : `in ${about}${duration(time - now)}`);

  switch (stage) {
    case 'UPCOMING': {
      const wait = trip.expectedDeparture - now;
      if (wait > 2 * DAY) return { headline: `In ${Math.round(wait / DAY)} days`, detail: null };
      return {
        headline: wait >= MINUTE ? `Leaves ${boarding.name} in ${duration(wait)}` : live ? "The train hasn't started yet" : 'Waiting for news from the train',
        detail: live ? null : 'Live updates start 3 hours before you board',
      };
    }
    case 'ON_THE_WAY':
      return { headline: `Reaches ${boarding.name} ${until(live?.expectedAtBoarding ?? trip.expectedDeparture)}`, detail: whereNow(trip) };
    case 'BOARDING':
      return { headline: `At ${boarding.name} now`, detail: `Leaves ${until(trip.expectedDeparture)}` };
    case 'ON_BOARD':
      return { headline: `Reaches ${destination.name} ${until(trip.expectedArrival)}`, detail: whereNow(trip) };
    case 'COMPLETED':
      return { headline: `Arrived at ${clockTime(trip.actualArrival ?? trip.expectedArrival)}`, detail: arrivalDelay(trip) };
  }
}

function whereNow({ live }: Trip): string | null {
  if (!live?.nextStop) return null;
  if (live.stopsToGo <= 1) return 'Next stop is yours';
  return `Next stop ${live.nextStop}, yours is ${live.stopsToGo - 1} after that`;
}

/** Over, and nothing left to do about it. A cancelled trip stays in view until it would have ended. */
export const isPast = (trip: Trip, now: number) =>
  trip.stage === 'COMPLETED' || (trip.stage === 'CANCELLED' && now > trip.scheduledArrival);

/** Never guesses: without a reported time, it says so. */
export function arrivalDelay({ stage, actualArrival, scheduledArrival }: Trip): string {
  if (stage === 'CANCELLED') return 'Cancelled';
  if (actualArrival === null) return 'Actual arrival time not reported';
  const minutes = Math.round((actualArrival - scheduledArrival) / MINUTE);
  if (minutes === 0) return 'On time';
  return `${duration(Math.abs(minutes) * MINUTE)} ${minutes > 0 ? 'late' : 'early'}`;
}
