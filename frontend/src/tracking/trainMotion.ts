import type { PositionUpdate } from '../api/trains';

/** A correction bigger than this is a real change of position, so gliding there would be misleading. */
const JUMP_KM = 5;
/** Smaller backward corrections make the train wait rather than visibly reverse. */
const HOLD_KM = 2;
/** Roughly how long, in ms, a correction takes to blend in. */
const BLEND_MS = 700;
const MS_PER_HOUR = 3_600_000;

/**
 * Turns an update every couple of seconds into a position for every frame.
 * Between updates the train keeps moving at its last speed, but never past its next stop.
 */
export class TrainMotion {
  private shownKm: number | null = null;
  private lastFrame = 0;
  private anchor: { km: number; kmPerMs: number; limitKm: number; at: number } | null = null;

  /** @param now a steady clock in ms, such as performance.now() */
  update(update: PositionUpdate, nextStopKm: number, now: number): void {
    this.anchor = {
      km: update.km,
      kmPerMs: (update.speedKmph / MS_PER_HOUR) * update.clockRate,
      limitKm: Math.max(nextStopKm, update.km),
      at: now,
    };
  }

  kmAt(now: number): number | null {
    if (!this.anchor) return null;
    const { km, kmPerMs, limitKm, at } = this.anchor;
    const target = Math.min(limitKm, km + kmPerMs * Math.max(0, now - at));

    if (this.shownKm === null || Math.abs(target - this.shownKm) > JUMP_KM) {
      this.shownKm = target;
    } else {
      const gap = target - this.shownKm;
      const holding = gap < 0 && gap > -HOLD_KM;
      if (!holding) this.shownKm += gap * (1 - Math.exp(-(now - this.lastFrame) / BLEND_MS));
    }
    this.lastFrame = now;
    return this.shownKm;
  }
}
