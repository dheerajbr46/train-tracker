import type { TrainType } from '../icons/trainTypes';
import { getJson } from './http';

export interface Station {
  code: string;
  name: string;
}

/** All times are epoch milliseconds, and null where the train starts or ends. */
export interface BoardTrain {
  number: string;
  name: string;
  type: TrainType;
  from: string | null;
  to: string | null;
  scheduledArrival: number | null;
  expectedArrival: number | null;
  scheduledDeparture: number | null;
  expectedDeparture: number | null;
  platform: string | null;
  status: 'SCHEDULED' | 'EXPECTED' | 'AT_STATION' | 'DEPARTED' | 'CANCELLED';
}

export interface Board {
  station: Station;
  asOf: number;
  trains: BoardTrain[];
}

export interface OtherTrain {
  number: string;
  name: string;
  type: TrainType;
  departure: number;
  arrival: number;
  km: number;
  /** Null if the train hasn't been heard from yet. */
  delayMs: number | null;
  fromRupees: number | null;
}

export const searchStations = (query: string, signal: AbortSignal) =>
  getJson<Station[]>(`/api/stations?q=${encodeURIComponent(query)}`, { signal });

export const fetchBoard = (code: string, signal: AbortSignal) =>
  getJson<Board>(`/api/stations/${encodeURIComponent(code)}/board`, { signal });

/** @param around when the traveller wanted to leave */
export const fetchTrainsBetween = (from: string, to: string, around: number, signal: AbortSignal) =>
  getJson<{ asOf: number; trains: OtherTrain[] }>(
    `/api/stations/${encodeURIComponent(from)}/trains-to/${encodeURIComponent(to)}?around=${around}`, { signal },
  );
