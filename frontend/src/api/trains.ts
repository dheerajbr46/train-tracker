import type { TrainType } from '../icons/trainTypes';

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

async function getJson<T>(url: string, signal: AbortSignal): Promise<T> {
  const response = await fetch(url, { signal });
  if (!response.ok) throw new Error(`Request failed with ${response.status}`);
  return (await response.json()) as T;
}

export function searchTrains(query: string, signal: AbortSignal): Promise<TrainSummary[]> {
  return getJson(`/api/trains?q=${encodeURIComponent(query)}`, signal);
}

export function fetchMapTrains(area: Area, signal: AbortSignal): Promise<MapView> {
  // Rounded outwards to about a kilometre, so the server learns no more than it needs.
  const query = new URLSearchParams({
    south: (Math.floor(area.south * 100) / 100).toString(),
    west: (Math.floor(area.west * 100) / 100).toString(),
    north: (Math.ceil(area.north * 100) / 100).toString(),
    east: (Math.ceil(area.east * 100) / 100).toString(),
  });
  return getJson(`/api/trains/map?${query}`, signal);
}

export function fetchTrain(number: string, signal: AbortSignal): Promise<TrainDetails> {
  return getJson(`/api/trains/${encodeURIComponent(number)}`, signal);
}

const RETRY_MS = 3_000;

/**
 * Opens the live stream and keeps it open. The browser retries a dropped connection by itself, but gives up
 * for good if the server answers with an error, as it does during a restart. That case is retried here.
 */
export function watchTrain(
  number: string,
  onUpdate: (update: PositionUpdate) => void,
  onConnectionChange: (connected: boolean) => void,
): () => void {
  let source: EventSource;
  let retry: ReturnType<typeof setTimeout> | undefined;

  function open() {
    source = new EventSource(`/api/trains/${encodeURIComponent(number)}/live`);
    source.onopen = () => onConnectionChange(true);
    source.onmessage = (event: MessageEvent<string>) => onUpdate(JSON.parse(event.data) as PositionUpdate);
    source.onerror = () => {
      onConnectionChange(false);
      if (source.readyState === EventSource.CLOSED) retry = setTimeout(open, RETRY_MS);
    };
  }

  open();
  return () => {
    clearTimeout(retry);
    source.close();
  };
}
