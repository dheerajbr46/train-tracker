import { describe, expect, it } from 'vitest';
import type { PositionUpdate } from '../api/trains';
import { TrainMotion } from './trainMotion';

const update = (km: number, speedKmph = 72): PositionUpdate => ({
  status: 'RUNNING', quality: 'LIVE', km, speedKmph, delayMs: 0, asOf: 0, clockRate: 1,
  observedAt: 0, nextStopIndex: 1, stops: [],
});

function run(motion: TrainMotion, from: number, to: number): number[] {
  const shown: number[] = [];
  for (let t = from; t <= to; t += 16) shown.push(motion.kmAt(t)!);
  return shown;
}

describe('TrainMotion', () => {
  it('has no position before the first update', () => {
    expect(new TrainMotion().kmAt(0)).toBeNull();
  });

  it('keeps moving between updates', () => {
    const motion = new TrainMotion();
    motion.update(update(10), 50, 0);
    const shown = run(motion, 0, 60_000);
    expect(shown.at(-1)).toBeCloseTo(11.2, 1); // 72 km/h for a minute
  });

  it('never runs past the next stop, even if updates stop arriving', () => {
    const motion = new TrainMotion();
    motion.update(update(10), 10.5, 0);
    expect(Math.max(...run(motion, 0, 600_000))).toBeLessThanOrEqual(10.5);
  });

  it('blends small corrections in without a visible jump', () => {
    const motion = new TrainMotion();
    motion.update(update(10, 0), 50, 0);
    motion.kmAt(0);
    motion.update(update(11, 0), 50, 16);
    const shown = run(motion, 16, 6_000);
    expect(shown[0]! - 10).toBeLessThan(0.05);
    expect(shown.at(-1)).toBeCloseTo(11, 2);
  });

  it('waits instead of reversing', () => {
    const motion = new TrainMotion();
    motion.update(update(10), 50, 0);
    motion.kmAt(0);
    motion.update(update(9.5), 50, 16);
    const shown = run(motion, 16, 60_000);
    shown.reduce((previous, km) => (expect(km).toBeGreaterThanOrEqual(previous), km));
  });

  it('jumps straight to a completely different position', () => {
    const motion = new TrainMotion();
    motion.update(update(300), 310, 0);
    motion.kmAt(0);
    motion.update(update(0, 0), 40, 16);
    expect(motion.kmAt(32)).toBe(0);
  });
});
