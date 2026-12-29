import { useRef } from 'react';
import { TrainIcon } from '../icons/TrainIcon';
import { TRAIN_GROUPS } from '../icons/trainGroups';
import { TRAIN_TYPES } from '../icons/trainTypes';

/** What each arrow and icon on the map means. */
export function Legend() {
  const dialog = useRef<HTMLDialogElement>(null);
  return (
    <>
      <button className="map-button" onClick={() => dialog.current?.showModal()}>Train types</button>
      <dialog
        ref={dialog}
        className="legend"
        aria-label="Train types"
        // A click on the dimmed map around it counts as one on the dialog itself.
        onClick={(event) => event.target === dialog.current && dialog.current.close()}
      >
        <header>
          <h2>Train types</h2>
          <button onClick={() => dialog.current?.close()}>Close</button>
        </header>
        <p className="muted">Zoomed out, trains are arrows or dots in these colours. Zoom in to see each train's own icon.</p>
        {TRAIN_GROUPS.map((group) => (
          <section key={group.id}>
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
      </dialog>
    </>
  );
}
