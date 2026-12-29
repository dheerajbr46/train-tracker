import { TRAIN_GROUPS, type TrainFilter } from '../icons/trainGroups';
import { TRAIN_TYPES } from '../icons/trainTypes';

/** Which trains the map shows. Also explains its colours. */
export function MapFilter({ filter, onChange }: { filter: TrainFilter; onChange: (filter: TrainFilter) => void }) {
  return (
    <div className="map-filter" role="group" aria-label="Show on the map">
      <button aria-pressed={!filter} onClick={() => onChange(null)}>All</button>
      {TRAIN_GROUPS.map((group) => {
        const chosen = filter?.group === group.id;
        return (
          <button key={group.id} aria-pressed={chosen} onClick={() => onChange(chosen ? null : { group: group.id })}>
            <i className="swatch" data-round={group.id === 'local'} style={{ background: group.uiColor }} />
            {chosen && filter.type ? TRAIN_TYPES[filter.type].label : group.short}
          </button>
        );
      })}
    </div>
  );
}
