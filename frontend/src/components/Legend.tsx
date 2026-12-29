import { TrainIcon } from '../icons/TrainIcon';
import { TRAIN_GROUPS } from '../icons/trainGroups';
import { TRAIN_TYPES } from '../icons/trainTypes';
import { Dialog } from './Dialog';

/** What each arrow and icon on the map means. */
export function Legend() {
  return (
    <Dialog title="Train types" button="Train types" buttonClass="map-button">
      <p className="muted">Zoomed out, trains are arrows or dots in these colours. Zoom in to see each train's own icon.</p>
      {TRAIN_GROUPS.map((group) => (
        <section key={group.id} className="legend-group">
          <h3>
            <i className="swatch" data-round={group.id === 'local'} style={{ background: group.uiColor }} />
            {group.label}
          </h3>
          <ul>
            {group.types.map((type) => (
              <li key={type}><TrainIcon type={type} />{type === 'OTHER' ? 'Type not known' : TRAIN_TYPES[type].label}</li>
            ))}
          </ul>
        </section>
      ))}
    </Dialog>
  );
}
