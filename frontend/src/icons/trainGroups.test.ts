import { describe, expect, it } from 'vitest';
import { TRAIN_GROUPS, typesIn } from './trainGroups';
import { TRAIN_TYPES } from './trainTypes';

describe('train groups', () => {
  it('put every kind of train in exactly one group', () => {
    const grouped = TRAIN_GROUPS.flatMap((group) => group.types);
    expect([...grouped].sort()).toEqual(Object.keys(TRAIN_TYPES).sort());
  });

  it('narrow a filter to one kind when asked', () => {
    expect(typesIn(null)).toEqual([]);
    expect(typesIn({ group: 'local' })).toContain('MEMU');
    expect(typesIn({ group: 'local', type: 'MEMU' })).toEqual(['MEMU']);
  });
});
