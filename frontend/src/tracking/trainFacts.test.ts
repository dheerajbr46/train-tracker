import { expect, it } from 'vitest';
import type { PositionUpdate } from '../api/trains';
import { trainFacts } from './trainFacts';

const stops = [{ name: 'Howrah' }, { name: 'Nagpur' }, { name: 'Mumbai' }];
const update = (changes: Partial<PositionUpdate>): PositionUpdate => ({
  status: 'RUNNING', quality: 'LIVE', km: 0, speedKmph: 77.6, delayMs: 13 * 60_000, asOf: 60_000, clockRate: 1,
  observedAt: 60_000, nextStopIndex: 1, stops: [], ...changes,
});

it('shows speed, delay and how fresh the report is', () => {
  expect(trainFacts(stops, update({}))).toEqual({
    movement: 'About 78 km/h', delay: { text: '13 min late', late: true }, trust: 'Live, reported just now',
  });
});

it('says where the train is when it is not moving', () => {
  expect(trainFacts(stops, update({ status: 'AT_STATION', nextStopIndex: 2 })).movement).toBe('Standing at Nagpur');
  expect(trainFacts(stops, update({ status: 'NOT_STARTED' })).movement).toBe('Waiting to leave Howrah');
  expect(trainFacts(stops, update({ status: 'ARRIVED', nextStopIndex: 2 }))).toMatchObject({ movement: 'Arrived at Mumbai', trust: null });
});
