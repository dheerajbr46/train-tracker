import { describe, expect, it } from 'vitest';
import { fitPlacement, rankPlacements } from './labelPlacement';

describe('rankPlacements', () => {
  it('prefers above when the track runs east to west', () => {
    expect(rankPlacements([90, 270])[0]).toBe('above');
  });

  it('moves to the side when the track runs north to south', () => {
    expect(rankPlacements([0, 180]).slice(0, 2)).toEqual(['right', 'left']);
  });

  it('avoids the side the track turns towards', () => {
    expect(rankPlacements([0, 90])[0]).toBe('left');
    expect(rankPlacements([-20, 200])[0]).toBe('right');
  });
});

describe('fitPlacement', () => {
  const visible = { left: 0, top: 70, right: 390, bottom: 450 };
  const label = { width: 160, height: 60 };

  it('uses the best side when there is room', () => {
    expect(fitPlacement(['right', 'left'], { x: 100, y: 200 }, label, visible)).toBe('right');
  });

  it('switches sides near the edge of the map', () => {
    expect(fitPlacement(['right', 'left'], { x: 300, y: 200 }, label, visible)).toBe('left');
  });

  it('stays where it is while that still fits', () => {
    expect(fitPlacement(['right', 'left'], { x: 197, y: 200 }, { width: 150, height: 60 }, visible, 'left')).toBe('left');
  });

  it('keeps clear of another label', () => {
    const taken = { left: 130, top: 150, right: 300, bottom: 250 };
    expect(fitPlacement(['right', 'below'], { x: 100, y: 200 }, label, visible, 'right', taken)).toBe('below');
  });

  it('falls back to the best side when nothing fits', () => {
    expect(fitPlacement(['above', 'right'], { x: -500, y: 0 }, label, visible)).toBe('above');
  });
});
