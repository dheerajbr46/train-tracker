import { describe, expect, it } from 'vitest';
import { ReplayFrames } from './replayFrames';

const MINUTE = 60_000;
const frames = new ReplayFrames({
  trains: [
    { number: '1', name: 'North', type: 'RAJDHANI' },
    { number: '2', name: 'Turns back', type: 'MEMU' },
  ],
  frames: [
    { at: 0, positions: [0, 20, 80, 1, 10, 75] },
    { at: 20 * MINUTE, positions: [0, 20.4, 80, 1, 30, 75] },
    { at: 40 * MINUTE, positions: [0, 20.8, 80] },
    { at: 200 * MINUTE, positions: [0, 24, 80] },
  ],
});

describe('replay', () => {
  it('moves trains smoothly between two reports', () => {
    const [train] = frames.trainsAt(30 * MINUTE, []);
    expect(train!.location.lat).toBeCloseTo(20.6);
    expect(train!.heading).toBeCloseTo(0);
    expect(train!.tail).toHaveLength(2);
  });

  it('does not fly a train across the country when it starts a new run', () => {
    expect(frames.trainsAt(10 * MINUTE, []).map((train) => train.number)).toEqual(['1']);
  });

  it('shows nothing where nothing was recorded', () => {
    expect(frames.trainsAt(100 * MINUTE, [])).toEqual([]);
  });

  it('skips the time when nothing was recorded', () => {
    expect(frames.skipGap(100 * MINUTE)).toBe(200 * MINUTE);
    expect(frames.skipGap(30 * MINUTE)).toBe(30 * MINUTE);
  });

  it('shows only the kinds asked for', () => {
    expect(frames.trainsAt(30 * MINUTE, ['MEMU'])).toEqual([]);
  });

  it('works to the very end', () => {
    expect(new ReplayFrames({ trains: [], frames: [] }).trainsAt(5, [])).toEqual([]);
  });
});
