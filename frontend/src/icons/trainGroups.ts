import type { TrainType } from './trainTypes';

export type GroupId = 'vande' | 'premium' | 'express' | 'local' | 'special';

export interface TrainGroup {
  id: GroupId;
  label: string;
  /** Short enough for a button on the map. */
  short: string;
  /**
   * Colour of its trains on the map. Checked to stay apart for colour-blind people, and trains also differ
   * in shape or can be filtered, so colour is never the only way to tell.
   */
  color: string;
  /** The same, but lighter in dark mode. For everything except the map, where trains have a white edge. */
  uiColor: string;
  types: TrainType[];
}

export const TRAIN_GROUPS: TrainGroup[] = [
  { id: 'vande', label: 'Vande Bharat family', short: 'Vande Bharat', color: '#1f5fd0', uiColor: 'light-dark(#1f5fd0, #5b91f0)',
    types: ['VANDE_BHARAT', 'VANDE_BHARAT_SLEEPER', 'AMRIT_BHARAT', 'NAMO_BHARAT'] },
  { id: 'premium', label: 'Rajdhani, Shatabdi and other premium', short: 'Premium', color: '#d9402a', uiColor: 'light-dark(#d9402a, #ec6a55)',
    types: ['RAJDHANI', 'SHATABDI', 'TEJAS', 'GATIMAAN', 'DURONTO', 'JAN_SHATABDI', 'HUMSAFAR', 'DOUBLE_DECKER', 'UDAY', 'GARIB_RATH'] },
  { id: 'express', label: 'Superfast, mail and express', short: 'Express', color: '#7a2f86', uiColor: 'light-dark(#7a2f86, #c07acb)',
    types: ['SUPERFAST', 'EXPRESS', 'INTERCITY', 'SAMPARK_KRANTI', 'MAHAMANA', 'ANTYODAYA'] },
  { id: 'local', label: 'Passenger and city locals', short: 'Local', color: '#1d9a6c', uiColor: 'light-dark(#1d9a6c, #2fb383)',
    types: ['PASSENGER', 'MEMU', 'DEMU', 'SUBURBAN'] },
  { id: 'special', label: 'Special, tourist and heritage', short: 'Special', color: '#6b7480', uiColor: 'light-dark(#6b7480, #98a2ae)',
    types: ['SPECIAL', 'TOURIST', 'HERITAGE', 'OTHER'] },
];

const byType = new Map(TRAIN_GROUPS.flatMap((group) => group.types.map((type) => [type, group] as const)));

export const groupOf = (type: TrainType): TrainGroup => byType.get(type)!;

/** Which kinds to show. Null means all of them. */
export type TrainFilter = { group: GroupId; type?: TrainType } | null;

export function typesIn(filter: TrainFilter): TrainType[] {
  if (!filter) return [];
  return filter.type ? [filter.type] : TRAIN_GROUPS.find((group) => group.id === filter.group)!.types;
}
