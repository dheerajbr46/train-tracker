import { expect, it } from 'vitest';
import type { Trip } from '../api/trips';
import { arrivalDelay, isPast, tripText } from './tripText';

const MINUTE = 60_000;
const HOUR = 60 * MINUTE;

const trip = (changes: Partial<Trip>, live: Partial<NonNullable<Trip['live']>> | null = {}): Trip => ({
  id: '1', trainNumber: '12001', trainName: 'Test', trainType: 'EXPRESS', distanceKm: 100, stage: 'ON_THE_WAY',
  boarding: { code: 'WL', name: 'Warangal' }, destination: { code: 'KMT', name: 'Khammam' },
  scheduledDeparture: 60 * MINUTE, expectedDeparture: 70 * MINUTE, actualDeparture: null,
  scheduledArrival: 160 * MINUTE, expectedArrival: 170 * MINUTE, actualArrival: null,
  live: live && {
    quality: 'LIVE', delayMs: 10 * MINUTE, expectedAtBoarding: 67 * MINUTE, boardingPlatform: '2',
    destinationPlatform: '1', nextStop: 'Kazipet', stopsToGo: 2, ...live,
  },
  change: null, lateStart: null, leaveMinutes: 60, shared: false, alerts: [],
  ...changes,
});

it('counts down to boarding, then to the destination', () => {
  expect(tripText(trip({}), 42 * MINUTE)).toEqual({
    headline: 'Reaches Warangal in 25 min', detail: 'Next stop Kazipet, yours is 1 after that',
  });
  expect(tripText(trip({ stage: 'ON_BOARD' }, { nextStop: 'Khammam', stopsToGo: 1 }), 100 * MINUTE)).toEqual({
    headline: 'Reaches Khammam in 1 h 10 min', detail: 'Next stop is yours',
  });
});

it('says when updates start for a trip that is still ahead', () => {
  const upcoming = trip({ stage: 'UPCOMING', expectedDeparture: 5 * HOUR }, null);
  expect(tripText(upcoming, 0)).toEqual({ headline: 'Leaves Warangal in 5 h', detail: 'Live updates start 3 hours before you board' });
  expect(tripText({ ...upcoming, expectedDeparture: 5 * 24 * HOUR }, 0).headline).toBe('In 5 days');
});

it('is less exact without a recent signal', () => {
  expect(tripText(trip({}, { quality: 'STALE' }), 42 * MINUTE).headline).toBe('Reaches Warangal in about 25 min');
});

it('never makes up an arrival time for the history', () => {
  expect(arrivalDelay(trip({ stage: 'COMPLETED', actualArrival: 173 * MINUTE }))).toBe('13 min late');
  expect(arrivalDelay(trip({ stage: 'COMPLETED', actualArrival: 158 * MINUTE }))).toBe('2 min early');
  expect(arrivalDelay(trip({ stage: 'COMPLETED' }))).toBe('Actual arrival time not reported');
});

it('keeps a cancelled trip in view until it would have ended', () => {
  const cancelled = trip({ stage: 'CANCELLED' }, null);
  expect(tripText(cancelled, 0).headline).toBe('This train is cancelled');
  expect(isPast(cancelled, 100 * MINUTE)).toBe(false);
  expect(isPast(cancelled, 161 * MINUTE)).toBe(true);
  expect(arrivalDelay(cancelled)).toBe('Cancelled');
});
