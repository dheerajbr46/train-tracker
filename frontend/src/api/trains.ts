import type { TrainType } from '../icons/trainTypes';
import { getJson } from './http';

export interface LatLng {
  lat: number;
  lng: number;
}

export interface TrainSummary {
  number: string;
  name: string;
  type: TrainType;
  /** Not every data source knows the end points before a train is opened. */
  from: string | null;
  to: string | null;
}

export interface TrainDetails {
  number: string;
  name: string;
  type: TrainType;
  simulated: boolean;
  stops: { code: string; name: string; km: number; location: LatLng }[];
  path: LatLng[];
}

export interface StopTime {
  scheduledArrival: number;
  expectedArrival: number;
  scheduledDeparture: number;
  expectedDeparture: number;
  /** Expected platform. It can change until the train arrives. */
  platform: string | null;
  /** True if the expected times above are what really happened. */
  recorded: boolean;
}

/** The visible part of the map. */
export interface Area {
  south: number;
  west: number;
  north: number;
  east: number;
}

export interface MapTrain {
  number: string;
  name: string;
  type: TrainType;
  location: LatLng;
  heading: number;
  nextStation: string;
}

export interface MapView {
  trains: MapTrain[];
  /** Trains in the area, which can be more than are listed. */
  total: number;
  /** How fast the trains' clock runs compared with real time. */
  clockRate: number;
}

/** One live update. All times are epoch milliseconds on the server's clock. */
export interface PositionUpdate {
  status: 'NOT_STARTED' | 'RUNNING' | 'AT_STATION' | 'ARRIVED';
  quality: 'LIVE' | 'ESTIMATED' | 'STALE';
  km: number;
  speedKmph: number;
  delayMs: number;
  asOf: number;
  clockRate: number;
  observedAt: number | null;
  nextStopIndex: number;
  stops: StopTime[];
}

/** The train that likely becomes this one. All times are epoch milliseconds. */
export interface LateStart {
  number: string;
  name: string;
  type: TrainType;
  from: string;
  station: string;
  scheduledArrival: number;
  expectedArrival: number;
  arrived: boolean;
  nextStation: string | null;
  quality: PositionUpdate['quality'];
  scheduledStart: number;
  likelyStart: number;
}

export interface UsualDelays {
  stations: { code: string; name: string; minutes: number }[];
  punctualPercent: number | null;
}

export const fetchIncoming = (number: string, signal: AbortSignal) =>
  getJson<LateStart>(`/api/trains/${encodeURIComponent(number)}/incoming`, { signal });

export const fetchUsualDelays = (number: string) =>
  getJson<UsualDelays>(`/api/trains/${encodeURIComponent(number)}/usual-delays`);

export function searchTrains(query: string, signal: AbortSignal): Promise<TrainSummary[]> {
  return getJson(`/api/trains?q=${encodeURIComponent(query)}`, { signal });
}

/** @param types only these kinds, or all if empty */
export function fetchMapTrains(area: Area, types: TrainType[], signal: AbortSignal): Promise<MapView> {
  // Rounded outwards to about a kilometre, so the server learns no more than it needs.
  const query = new URLSearchParams({
    south: (Math.floor(area.south * 100) / 100).toString(),
    west: (Math.floor(area.west * 100) / 100).toString(),
    north: (Math.ceil(area.north * 100) / 100).toString(),
    east: (Math.ceil(area.east * 100) / 100).toString(),
    type: types.join(','),
  });
  return getJson(`/api/trains/map?${query}`, { signal });
}

export function fetchTrain(number: string, signal: AbortSignal): Promise<TrainDetails> {
  return getJson(`/api/trains/${encodeURIComponent(number)}`, { signal });
}

const RETRY_MS = 3_000;

/**
 * Opens the live stream and keeps it open. The browser retries a dropped connection by itself, but gives up
 * for good if the server answers with an error, as it does during a restart. That case is retried here.
 * The stream is closed while the page is hidden, because every watched train uses up paid requests.
 */
export function watchTrain(
  number: string,
  onUpdate: (update: PositionUpdate) => void,
  onConnectionChange: (connected: boolean) => void,
): () => void {
  let source: EventSource | undefined;
  let retry: ReturnType<typeof setTimeout> | undefined;

  function open() {
    const stream = new EventSource(`/api/trains/${encodeURIComponent(number)}/live`);
    source = stream;
    stream.onopen = () => onConnectionChange(true);
    stream.onmessage = (event: MessageEvent<string>) => onUpdate(JSON.parse(event.data) as PositionUpdate);
    stream.onerror = () => {
      onConnectionChange(false);
      if (stream.readyState === EventSource.CLOSED) retry = setTimeout(open, RETRY_MS);
    };
  }

  function close() {
    clearTimeout(retry);
    source?.close();
  }

  function onVisibilityChange() {
    close();
    if (!document.hidden) open();
  }

  if (!document.hidden) open();
  document.addEventListener('visibilitychange', onVisibilityChange);
  return () => {
    document.removeEventListener('visibilitychange', onVisibilityChange);
    close();
  };
}
