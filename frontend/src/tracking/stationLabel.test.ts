import { expect, it } from 'vitest';
import type { PositionUpdate } from '../api/trains';
import { currentStop, stationLabel } from './stationLabel';

const MINUTE = 60_000;
const stop = (arrival: number, departure: number, platform: string | null = '4') => ({
  scheduledArrival: arrival * MINUTE, expectedArrival: arrival * MINUTE,
  scheduledDeparture: departure * MINUTE, expectedDeparture: departure * MINUTE, platform, recorded: false,
});

const at = (minute: number, changes: Partial<PositionUpdate> = {}): PositionUpdate => ({
  status: 'RUNNING', quality: 'LIVE', km: 0, speedKmph: 60, delayMs: 0, asOf: minute * MINUTE, clockRate: 1,
  observedAt: 0, nextStopIndex: 1, stops: [stop(0, 0), stop(60, 63), stop(120, 120)], ...changes,
});

it('keeps to the minutes while the train is far away', () => {
  expect(stationLabel(at(40), 1, false)).toEqual({ timing: 'in 20 min', detail: null });
});

it('adds platform and halt in the last ten minutes, or when the station is tapped', () => {
  const detail = 'Expected platform 4 · 3 min stop';
  expect(stationLabel(at(52), 1, false)).toEqual({ timing: 'in 8 min', detail });
  expect(stationLabel(at(20), 1, true)).toEqual({ timing: 'in 40 min', detail });
});

it('hides the platform and says "about" when there is no recent signal', () => {
  expect(stationLabel(at(52, { quality: 'STALE' }), 1, false)).toEqual({ timing: 'in about 8 min', detail: '3 min stop' });
});

it('leaves the platform out when it is unknown', () => {
  expect(stationLabel(at(52, { stops: [stop(0, 0), stop(60, 63, null)] }), 1, false).detail).toBe('3 min stop');
});

it('shows the departure while the train stands at the station', () => {
  const update = at(61, { status: 'AT_STATION', nextStopIndex: 2 });
  expect(currentStop(update)).toBe(1);
  expect(stationLabel(update, 1, false).timing).toMatch(/^Leaves /);
  expect(stationLabel(update, 0, true).timing).toBe('Already passed');
});

it('shows the arrival at the last station', () => {
  const update = at(125, { status: 'ARRIVED', nextStopIndex: 2 });
  expect(stationLabel(update, 2, false)).toMatchObject({ detail: null, timing: expect.stringMatching(/^Arrived /) });
});
