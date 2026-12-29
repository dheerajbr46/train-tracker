import type { TrainType } from '../icons/trainTypes';
import { travellerKey } from '../trips/travellerKey';
import { getJson, request } from './http';
import type { Disruption } from './explore';
import type { LateStart, PositionUpdate } from './trains';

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
  stage: 'UPCOMING' | 'ON_THE_WAY' | 'BOARDING' | 'ON_BOARD' | 'COMPLETED' | 'CANCELLED';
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
  /** What's announced for this run of the train. */
  change: { kind: Disruption['kind']; message: string | null } | null;
  /** Why the train will probably start late, or did. */
  lateStart: LateStart | null;
  /** How long before the train to be told to set off. Null means never. */
  leaveMinutes: number | null;
  shared: boolean;
  /** Newest first. */
  alerts: TripAlert[];
}

export interface TripAlert {
  kind: 'CANCELLED' | 'CHANGED' | 'LATE_START' | 'LATE' | 'REFUND' | 'PLATFORM' | 'LEAVE_NOW' | 'BOARD_SOON' | 'GET_OFF_SOON';
  title: string;
  body: string;
  at: number;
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

export async function setReminder(id: string, minutes: number | null): Promise<void> {
  await request(`/api/trips/${encodeURIComponent(id)}/reminder`, {
    method: 'PUT',
    headers: { ...headers(), 'Content-Type': 'application/json' },
    body: JSON.stringify({ minutes }),
  });
}

/** Makes a link to the trip that anybody can open, and returns its address. */
export async function shareTrip(id: string): Promise<string> {
  const { token } = await getJson<{ token: string }>(`/api/trips/${encodeURIComponent(id)}/share`, { method: 'PUT', headers: headers() });
  return `${window.location.origin}/?shared=${encodeURIComponent(token)}`;
}

export async function stopSharing(id: string): Promise<void> {
  await request(`/api/trips/${encodeURIComponent(id)}/share`, { method: 'DELETE', headers: headers() });
}

export const fetchSharedTrip = (token: string, signal: AbortSignal) =>
  getJson<Trips>(`/api/trips/shared/${encodeURIComponent(token)}`, { signal });

export const fetchPushKey = () => getJson<{ publicKey: string }>('/api/push/key');

export async function savePushSubscription(subscription: PushSubscription): Promise<void> {
  const { endpoint, keys } = subscription.toJSON();
  await request('/api/push/subscription', {
    method: 'PUT',
    headers: { ...headers(), 'Content-Type': 'application/json' },
    body: JSON.stringify({ endpoint, publicKey: keys?.p256dh, auth: keys?.auth }),
  });
}

export async function removePushSubscription(endpoint: string): Promise<void> {
  await request('/api/push/subscription', {
    method: 'DELETE',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ endpoint }),
  });
}
