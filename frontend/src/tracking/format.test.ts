import { expect, it } from 'vitest';
import { delayLabel, duration, haltLabel } from './format';

const MINUTE = 60_000;
const stop = (halt: number) => ({
  scheduledArrival: 0, expectedArrival: 0, scheduledDeparture: halt * MINUTE, expectedDeparture: halt * MINUTE, platform: '1', recorded: false,
});

it('shows how long a train halts, but not where it starts or ends', () => {
  expect(haltLabel(stop(3))).toBe('3 min');
  expect(haltLabel(stop(0))).toBeNull();
});

it('describes delays and long durations', () => {
  expect(delayLabel(0).text).toBe('On time');
  expect(delayLabel(65 * MINUTE)).toEqual({ text: '1 h 5 min late', late: true });
  expect(duration(120 * MINUTE)).toBe('2 h');
});
