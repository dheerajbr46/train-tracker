import { expect, it } from 'vitest';
import { RouteLine } from './routeLine';

const line = new RouteLine([{ lat: 0, lng: 0 }, { lat: 0, lng: 1 }, { lat: 1, lng: 1 }]);

it('measures distance along the line', () => {
  expect(line.lengthKm).toBeCloseTo(222.39, 1);
});

it('finds points part of the way along', () => {
  const point = line.pointAt(line.lengthKm * 0.75);
  expect(point.lat).toBeCloseTo(0.5, 3);
  expect(point.lng).toBeCloseTo(1, 5);
});

it('stays on the line when asked for a point beyond either end', () => {
  expect(line.pointAt(-5)).toEqual({ lat: 0, lng: 0 });
  expect(line.pointAt(9999)).toEqual({ lat: 1, lng: 1 });
});

it('returns the covered part of the line', () => {
  expect(line.pathUpTo(line.lengthKm * 0.75)).toHaveLength(3);
});

it('knows which way the train is heading', () => {
  expect(line.headingAt(10)).toBeCloseTo(90, 1);
  expect(line.headingAt(200)).toBeCloseTo(0, 1);
});

it('returns the line between two points along it', () => {
  const [from, to] = [line.lengthKm * 0.25, line.lengthKm * 0.75];
  expect(line.pathBetween(from, to)).toEqual([line.pointAt(from), { lat: 0, lng: 1 }, line.pointAt(to)]);
  expect(line.pathBetween(from, from + 1)).toHaveLength(2);
});
