import type { TrainType } from '../icons/trainTypes';
import { travellerKey } from '../trips/travellerKey';
import { getJson, request } from './http';
import type { PositionUpdate } from './trains';

export interface Place {
  code: string;
  name: string;
}

/** A saved trip. All times are epoch milliseconds on the server's clock. */
export interface Trip {
  id: string;
  trainNumber: string;
  trainName: string;
  trainType: TrainType;
  boarding: Place;
  destination: Place;
  distanceKm: number;
  stage: 'UPCOMING' | 'ON_THE_WAY' | 'BOARDING' | 'ON_BOARD' | 'COMPLETED';
  scheduledDeparture: number;
  expectedDeparture: number;
  /** Null if the train's real time wasn't reported. */
  actualDeparture: number | null;
  scheduledArrival: number;
  expectedArrival: number;
  actualArrival: number | null;
  /** Null until the train is being followed, and once the trip is completed. */
  live: {
    quality: PositionUpdate['quality'];
    delayMs: number;
    expectedAtBoarding: number;
    boardingPlatform: string | null;
    destinationPlatform: string | null;
    nextStop: string | null;
    /** Stops until the boarding station, then until the destination. */
    stopsToGo: number;
  } | null;
}

export interface Trips {
  asOf: number;
  trips: Trip[];
}

export interface Departure {
  runStart: number;
  scheduledDeparture: number;
}

export interface NewTrip {
  trainNumber: string;
  runStart: number;
  boarding: string;
  destination: string;
}

const headers = () => ({ 'X-Traveller-Key': travellerKey() });

export const fetchTrips = (signal: AbortSignal) => getJson<Trips>('/api/trips', { headers: headers(), signal });

export const fetchDepartures = (train: string, from: string, signal: AbortSignal) =>
  getJson<Departure[]>(`/api/trips/departures?${new URLSearchParams({ train, from })}`, { signal });

export async function addTrip(trip: NewTrip): Promise<void> {
  await request('/api/trips', {
    method: 'POST',
    headers: { ...headers(), 'Content-Type': 'application/json' },
    body: JSON.stringify(trip),
  });
}

export async function removeTrip(id: string): Promise<void> {
  await request(`/api/trips/${encodeURIComponent(id)}`, { method: 'DELETE', headers: headers() });
}
