import type { LatLng } from '../api/trains';

/** Position on a world map one unit wide, as Google Maps draws it. */
export function toWorld({ lat, lng }: LatLng): { x: number; y: number } {
  const sine = Math.sin((lat * Math.PI) / 180);
  return { x: lng / 360 + 0.5, y: 0.5 - Math.log((1 + sine) / (1 - sine)) / (4 * Math.PI) };
}

/** Compass direction from one place to another, as it looks on the map. Null if they're the same. */
export function bearingOnMap(from: LatLng, to: LatLng): number | null {
  const a = toWorld(from);
  const b = toWorld(to);
  if (Math.abs(a.x - b.x) + Math.abs(a.y - b.y) < 1e-7) return null;
  return ((Math.atan2(b.x - a.x, a.y - b.y) * 180) / Math.PI + 360) % 360;
}
