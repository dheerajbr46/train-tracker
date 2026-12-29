import { expect, it } from 'vitest';
import type { Trip } from '../api/trips';
import { CLAIMS, claimsNow } from './claims';

const HOUR = 3_600_000;
const live = {
  quality: 'LIVE', delayMs: 0, expectedAtBoarding: 0, boardingPlatform: null, destinationPlatform: null, nextStop: null, stopsToGo: 1,
} as const;
const trip = (changes: Partial<Trip>): Trip => ({
  id: '1', trainNumber: '12001', trainName: 'Test', trainType: 'EXPRESS', distanceKm: 100, stage: 'ON_THE_WAY',
  boarding: { code: 'WL', name: 'Warangal' }, destination: { code: 'KMT', name: 'Khammam' },
  scheduledDeparture: 0, expectedDeparture: 0, actualDeparture: null, scheduledArrival: 5 * HOUR, expectedArrival: 5 * HOUR,
  actualArrival: null, live, change: null, lateStart: null, leaveMinutes: null, shared: false, alerts: [], ...changes,
});

it('offers nothing on an ordinary trip', () => {
  expect(claimsNow(trip({}))).toEqual([]);
});

it('offers the refund for a late train only until it leaves, and only from a real report', () => {
  const late = { expectedDeparture: 3.5 * HOUR, expectedArrival: 8.5 * HOUR };
  expect(claimsNow(trip(late))).toEqual(['late']);
  expect(claimsNow(trip({ ...late, stage: 'ON_BOARD' }))).toEqual([]);
  expect(claimsNow(trip({ ...late, live: { ...live, quality: 'STALE' } }))).toEqual([]);
  expect(claimsNow(trip({ expectedDeparture: 3 * HOUR }))).toEqual([]); // The rule says more than three hours.
});

it('offers a meal only on the trains that have it', () => {
  const late = { expectedArrival: 7 * HOUR, stage: 'ON_BOARD' } as const;
  expect(claimsNow(trip({ ...late, trainType: 'RAJDHANI' }))).toEqual(['meal']);
  expect(claimsNow(trip(late))).toEqual([]);
});

it('follows what was announced', () => {
  expect(claimsNow(trip({ stage: 'CANCELLED', live: null }))).toEqual(['cancelled']);
  expect(claimsNow(trip({ change: { kind: 'DIVERTED', message: null } }))).toEqual(['diverted']);
});

it('has a source for every claim', () => {
  expect(CLAIMS.every((claim) => claim.source.url.startsWith('https://'))).toBe(true);
});
