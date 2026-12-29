import type { CanvasTrain } from '../map/trainCanvas';
import type { ReplayFrames } from './replayFrames';

/** A whole day takes this long to play. */
const DAY_PLAYS_IN_MS = 45_000;
const SPEED = (24 * 60 * 60_000) / DAY_PLAYS_IN_MS;

/** Runs the replay's clock. The map and the controls both listen to it, so they can't disagree. */
export class ReplayPlayer {
  time: number;
  playing: boolean;
  types: string[] = [];
  private readonly listeners = new Set<() => void>();
  private lastTick = performance.now();
  private frame: number;

  constructor(readonly frames: ReplayFrames) {
    this.time = frames.start;
    this.playing = !window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    this.frame = requestAnimationFrame(this.tick);
  }

  trains(): CanvasTrain[] {
    return this.frames.trainsAt(this.time, this.types);
  }

  toggle(): void {
    if (!this.playing && this.time >= this.frames.end) this.time = this.frames.start;
    this.playing = !this.playing;
  }

  seek(time: number): void {
    this.time = time;
  }

  /** Calls the listener on every frame. Returns how to stop. */
  onTick(listener: () => void): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }

  destroy(): void {
    cancelAnimationFrame(this.frame);
    this.listeners.clear();
  }

  private readonly tick = (now: number): void => {
    // A page in the background gets no frames, and must not leap ahead when it comes back.
    const elapsed = Math.min(100, now - this.lastTick);
    this.lastTick = now;
    if (this.playing) {
      this.time = Math.min(this.frames.end, this.frames.skipGap(this.time + elapsed * SPEED));
      if (this.time >= this.frames.end) this.playing = false;
    }
    this.listeners.forEach((listener) => listener());
    this.frame = requestAnimationFrame(this.tick);
  };
}
