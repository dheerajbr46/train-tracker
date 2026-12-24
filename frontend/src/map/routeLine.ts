import type { LatLng } from '../api/trains';
import { distanceKm, radians } from './distance';

/** A track line that can answer "what point is this many km along?" */
export class RouteLine {
  private readonly cumulativeKm: number[] = [0];

  constructor(readonly path: LatLng[]) {
    if (path.length < 2) throw new Error('A route needs at least two points');
    for (let i = 1; i < path.length; i++) {
      this.cumulativeKm.push(this.cumulativeKm[i - 1]! + distanceKm(path[i - 1]!, path[i]!));
    }
  }

  get lengthKm(): number {
    return this.cumulativeKm.at(-1)!;
  }

  pointAt(km: number): LatLng {
    const { index, fraction } = this.locate(km);
    const from = this.path[index]!;
    const to = this.path[index + 1]!;
    return { lat: from.lat + (to.lat - from.lat) * fraction, lng: from.lng + (to.lng - from.lng) * fraction };
  }

  /** Direction of travel in degrees clockwise from north. */
  headingAt(km: number): number {
    const { index } = this.locate(km);
    const from = this.path[index]!;
    const to = this.path[index + 1]!;
    const east = (to.lng - from.lng) * Math.cos(radians(from.lat));
    return (Math.atan2(east, to.lat - from.lat) * 180) / Math.PI;
  }

  /** The part of the line already covered, ending exactly at this distance. */
  pathUpTo(km: number): LatLng[] {
    const { index } = this.locate(km);
    return [...this.path.slice(0, index + 1), this.pointAt(km)];
  }

  /** The part of the line between two distances. */
  pathBetween(fromKm: number, toKm: number): LatLng[] {
    const from = this.locate(fromKm).index;
    const to = this.locate(toKm).index;
    return [this.pointAt(fromKm), ...this.path.slice(from + 1, to + 1), this.pointAt(toKm)];
  }

  private locate(km: number): { index: number; fraction: number } {
    const target = Math.min(Math.max(km, 0), this.lengthKm);
    let low = 0;
    let high = this.path.length - 2;
    while (low < high) {
      const middle = Math.ceil((low + high) / 2);
      if (this.cumulativeKm[middle]! <= target) low = middle;
      else high = middle - 1;
    }
    const segment = this.cumulativeKm[low + 1]! - this.cumulativeKm[low]!;
    return { index: low, fraction: segment === 0 ? 0 : (target - this.cumulativeKm[low]!) / segment };
  }
}
