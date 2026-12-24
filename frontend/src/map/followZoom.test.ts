import { expect, it } from 'vitest';
import { followZoom } from './followZoom';

it('zooms in close for real trains and stays further out for sped-up demo trains', () => {
  expect(followZoom(1)).toBe(14);
  expect(followZoom(4)).toBe(12);
  expect(followZoom(20)).toBe(11);
});
