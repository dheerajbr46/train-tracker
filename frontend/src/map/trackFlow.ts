import type { LatLng } from '../api/trains';

const DASH_SPACING_PX = 28;
/** Screen pixels a second for each km/h, so 80 km/h drifts at 20 px a second. */
const PX_PER_KMH = 0.25;
/** Smooth enough for a drifting dash, at a third of the work of redrawing every frame. */
const FRAME_MS = 50;

/**
 * Dashes of light that run along the track ahead of a moving train, faster for faster trains.
 * They show that a train is moving when the map is too zoomed out to see it, without moving the train itself.
 */
export class TrackFlow {
  private readonly line: google.maps.Polyline;
  private readonly still = window.matchMedia('(prefers-reduced-motion: reduce)');
  private offset = 0;
  private drawnAt = 0;
  private speedKmph = 0;

  constructor(map: google.maps.Map) {
    this.line = new google.maps.Polyline({ map, path: [], strokeOpacity: 0, zIndex: 4, clickable: false });
  }

  /** @param speedKmph zero hides the dashes */
  setSpeed(speedKmph: number): void {
    this.speedKmph = this.still.matches ? 0 : speedKmph;
    this.line.setVisible(this.speedKmph > 0);
  }

  setPath(path: LatLng[]): void {
    this.line.setPath(path);
  }

  animate(now: number): void {
    if (this.speedKmph <= 0 || now - this.drawnAt < FRAME_MS) return;
    const elapsed = Math.min(now - this.drawnAt, 1_000);
    this.drawnAt = now;
    this.offset = (this.offset + (this.speedKmph * PX_PER_KMH * elapsed) / 1_000) % DASH_SPACING_PX;
    this.line.set('icons', [
      {
        icon: { path: 'M 0,-1.5 0,1.5', strokeColor: '#ffd83d', strokeOpacity: 1, strokeWeight: 3, scale: 2 },
        offset: `${this.offset.toFixed(1)}px`,
        repeat: `${DASH_SPACING_PX}px`,
      },
    ]);
  }

  destroy(): void {
    this.line.setMap(null);
  }
}
