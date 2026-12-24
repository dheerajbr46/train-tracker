import type { LatLng, MapView } from '../api/trains';
import { TrainIcon } from '../icons/TrainIcon';
import type { LocationState } from '../location/useLocation';
import { distanceKm } from '../map/distance';

const LISTED = 12;

interface Props {
  view: MapView | null;
  failed: boolean;
  /** Trains are listed nearest to this point first. */
  centre: LatLng | null;
  location: LocationState;
  onSelect: (number: string) => void;
}

/** What the panel shows before a train is chosen. Also the way to reach map trains by keyboard. */
export function NearbyTrains({ view, failed, centre, location, onSelect }: Props) {
  const near = location.status === 'found' ? location.position : null;
  const from = near ?? centre;
  const trains = view && from
    ? view.trains
        .map((train) => ({ train, km: distanceKm(from, train.location) }))
        .sort((a, b) => a.km - b.km)
        .slice(0, LISTED)
    : [];

  return (
    <>
      <h1 className="home-title">{near ? 'Trains near you' : 'Trains running now'}</h1>
      {location.status === 'blocked' && (
        <p className="notice">Location is blocked, so this shows all of India. You can allow it in your browser's site settings.</p>
      )}
      {location.status === 'unavailable' && <p className="notice">Your location couldn't be found, so this shows all of India.</p>}
      {failed ? (
        <p className="muted" role="status">Can't load trains right now. Trying again…</p>
      ) : (
        view && <p className="muted" role="status">{summary(view)}</p>
      )}
      <ul className="nearby">
        {trains.map(({ train, km }) => (
          <li key={train.number}>
            <button onClick={() => onSelect(train.number)}>
              <TrainIcon type={train.type} />
              <span>
                <strong>{train.name}</strong>
                <small>Next: {train.nextStation}</small>
              </span>
              {near && <span className="away">{km < 10 ? km.toFixed(1) : Math.round(km)} km</span>}
            </button>
          </li>
        ))}
      </ul>
    </>
  );
}

function summary({ trains, total }: MapView): string {
  if (total === 0) return 'No trains in this part of the map. Zoom out to see more.';
  if (total > trains.length) return `Showing ${trains.length} of ${total} trains here. Zoom in to see the rest.`;
  return total === 1 ? '1 train in this part of the map' : `${total} trains in this part of the map`;
}
