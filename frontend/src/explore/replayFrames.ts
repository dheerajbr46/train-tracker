import type { Replay } from '../api/explore';
import type { LatLng } from '../api/trains';
import { bearingOnMap } from '../map/mercator';
import type { CanvasTrain } from '../map/trainCanvas';

/** With a longer gap between two reports, nobody knows where the trains were, so nothing is drawn. */
export const MAX_GAP_MS = 35 * 60_000;
/** Further than a train goes between two reports: it finished and started its next run. */
const JUMP_DEGREES = 2;
const TAIL_STEPS = 3;

/** A replay that can be asked where the trains were at any moment. */
export class ReplayFrames {
  readonly start: number;
  readonly end: number;
  private readonly at: number[];
  private readonly positions: Map<number, LatLng>[];

  constructor(private readonly replay: Replay) {
    this.at = replay.frames.map((frame) => frame.at);
    this.start = this.at[0] ?? 0;
    this.end = this.at[this.at.length - 1] ?? 0;
    this.positions = replay.frames.map(({ positions }) => {
      const byTrain = new Map<number, LatLng>();
      for (let i = 0; i < positions.length; i += 3) {
        byTrain.set(positions[i]!, { lat: positions[i + 1]!, lng: positions[i + 2]! });
      }
      return byTrain;
    });
  }

  /** @param types only these kinds, or all if empty */
  trainsAt(time: number, types: string[]): CanvasTrain[] {
    const next = this.at.findIndex((at) => at > time);
    const index = next === -1 ? this.at.length - 2 : Math.max(0, next - 1);
    const before = this.at[index];
    const after = this.at[index + 1];
    if (before === undefined || after === undefined || after - before > MAX_GAP_MS) return [];
    const fraction = Math.min(1, Math.max(0, (time - before) / (after - before)));

    const trains: CanvasTrain[] = [];
    for (const [id, from] of this.positions[index]!) {
      const train = this.replay.trains[id]!;
      const to = this.positions[index + 1]!.get(id);
      if (!to || isJump(from, to) || (types.length > 0 && !types.includes(train.type))) continue;
      trains.push({
        ...train,
        location: { lat: from.lat + (to.lat - from.lat) * fraction, lng: from.lng + (to.lng - from.lng) * fraction },
        heading: bearingOnMap(from, to) ?? 0,
        tail: this.tail(id, index),
      });
    }
    return trains;
  }

  /** The same moment, or if nothing was recorded around it, the next one when something was. */
  skipGap(time: number): number {
    const next = this.at.findIndex((at) => at > time);
    if (next < 1) return time;
    return this.at[next]! - this.at[next - 1]! > MAX_GAP_MS ? this.at[next]! : time;
  }

  private tail(id: number, index: number): LatLng[] {
    const tail: LatLng[] = [];
    let newer = this.positions[index + 1]!.get(id)!;
    for (let i = index; i >= 0 && tail.length < TAIL_STEPS; i--) {
      const older = this.positions[i]!.get(id);
      if (!older || isJump(older, newer) || this.at[i + 1]! - this.at[i]! > MAX_GAP_MS) break;
      tail.push(older);
      newer = older;
    }
    return tail;
  }
}

const isJump = (a: LatLng, b: LatLng) => Math.abs(a.lat - b.lat) > JUMP_DEGREES || Math.abs(a.lng - b.lng) > JUMP_DEGREES;
