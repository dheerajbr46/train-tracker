import type { TrainType } from '../icons/trainTypes';
import { getJson } from './http';

export interface Overview {
  running: number;
  total: number;
  types: { type: TrainType; running: number; total: number }[];
}

export interface DirectoryTrain {
  number: string;
  name: string;
  type: TrainType;
  from: string | null;
  to: string | null;
  km: number | null;
  minutes: number | null;
  running: boolean;
  nextStation: string | null;
  /** Typical price of the cheapest ticket for the whole route. */
  fromRupees: number | null;
}

export interface Directory {
  total: number;
  pageSize: number;
  trains: DirectoryTrain[];
}

export interface Disruption {
  number: string;
  name: string;
  type: TrainType;
  from: string | null;
  to: string | null;
  startDate: string | null;
  kind: 'CANCELLED' | 'PARTLY_CANCELLED' | 'DIVERTED' | 'RESCHEDULED' | 'OTHER';
  message: string | null;
}

export interface Fare {
  code: string;
  label: string;
  /** Typical price, or null if there's nothing to base one on. */
  rupees: number | null;
}

export interface Replay {
  trains: { number: string; name: string; type: TrainType }[];
  /** Positions are triples: index into the trains, latitude, longitude. */
  frames: { at: number; positions: number[] }[];
}

export const fetchOverview = (signal: AbortSignal) => getJson<Overview>('/api/explore/overview', { signal });

export function fetchDirectory(types: TrainType[], runningOnly: boolean, page: number, signal: AbortSignal): Promise<Directory> {
  const query = new URLSearchParams({ type: types.join(','), running: String(runningOnly), page: String(page) });
  return getJson(`/api/explore/trains?${query}`, { signal });
}

export const fetchDisruptions = (signal: AbortSignal) => getJson<Disruption[]>('/api/explore/disruptions', { signal });

export const fetchReplay = (signal: AbortSignal) => getJson<Replay>('/api/explore/replay', { signal });

const stretch = (from: string, to: string) => new URLSearchParams({ from, to });

export const fetchFares = (number: string, from: string, to: string, signal: AbortSignal) =>
  getJson<Fare[]>(`/api/explore/fares/${encodeURIComponent(number)}?${stretch(from, to)}`, { signal });

/** The real price for the next departure. Each new question uses one of the source's paid requests. */
export const fetchExactFare = (number: string, code: string, from: string, to: string) =>
  getJson<{ rupees: number; date: string }>(
    `/api/explore/fares/${encodeURIComponent(number)}/${encodeURIComponent(code)}?${stretch(from, to)}`,
  );
