import { expect, it } from 'vitest';
import { trainIconSvg } from './trainIcon';
import { TRAIN_TYPES, type TrainType } from './trainTypes';

const types = Object.keys(TRAIN_TYPES) as TrainType[];

it('gives every type its own icon and code', () => {
  expect(new Set(types.map(trainIconSvg)).size).toBe(types.length);
  expect(new Set(types.map((type) => TRAIN_TYPES[type].code)).size).toBe(types.length);
});

it('still shows a train for a type this version does not know', () => {
  expect(trainIconSvg('BULLET_TRAIN' as TrainType)).toBe(trainIconSvg('OTHER'));
});
