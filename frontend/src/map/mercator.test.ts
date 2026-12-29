import { describe, expect, it } from 'vitest';
import { bearingOnMap, toWorld } from './mercator';

describe('map projection', () => {
  it('puts the middle of the world in the middle', () => {
    expect(toWorld({ lat: 0, lng: 0 })).toEqual({ x: 0.5, y: 0.5 });
  });

  it('knows which way is which', () => {
    const delhi = { lat: 28.6, lng: 77.2 };
    expect(bearingOnMap(delhi, { lat: 30, lng: 77.2 })).toBeCloseTo(0);
    expect(bearingOnMap(delhi, { lat: 28.6, lng: 80 })).toBeCloseTo(90);
    expect(bearingOnMap(delhi, { lat: 20, lng: 77.2 })).toBeCloseTo(180);
    expect(bearingOnMap(delhi, delhi)).toBeNull();
  });
});
