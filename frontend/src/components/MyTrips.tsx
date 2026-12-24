import { useState } from 'react';
import { removeTrip, type Trip, type Trips } from '../api/trips';
import { TrainIcon } from '../icons/TrainIcon';
import { clockTime, delayLabel } from '../tracking/format';
import { arrivalDelay, tripDate, tripText } from '../trips/tripText';

interface Props {
  saved: Trips | null;
  failed: boolean;
  onChanged: () => void;
  onShowTrain: (trip: Trip) => void;
}

export function MyTrips({ saved, failed, onChanged, onShowTrain }: Props) {
  if (!saved) {
    return <p className="muted" role="status">{failed ? "Can't load your trips right now. Trying again…" : 'Loading your trips…'}</p>;
  }
  const active = saved.trips.filter((trip) => trip.stage !== 'COMPLETED');
  const history = saved.trips.filter((trip) => trip.stage === 'COMPLETED').reverse();

  return (
    <>
      {failed && <p className="notice" role="status">Can't update your trips right now. Trying again…</p>}
      {saved.trips.length === 0 && (
        <div className="empty">
          <h1>No trips yet</h1>
          <p>Open the train you're taking and choose <b>Add to my trips</b>. You'll see here when it reaches your station, and then your destination.</p>
        </div>
      )}
      {active.map((trip) => (
        <TripCard key={trip.id} trip={trip} now={saved.asOf} onChanged={onChanged} onShowTrain={onShowTrain} />
      ))}
      {history.length > 0 && (
        <section>
          <h2 className="section-title">Past trips</h2>
          <ul className="history">
            {history.map((trip) => (
              <li key={trip.id}>
                <TrainIcon type={trip.trainType} />
                <div>
                  <strong>{trip.boarding.name} to {trip.destination.name}</strong>
                  <small>{trip.trainName} ({trip.trainNumber})</small>
                  <small>
                    {tripDate(trip.scheduledDeparture)}, {clockTime(trip.actualDeparture ?? trip.scheduledDeparture)} to{' '}
                    {clockTime(trip.actualArrival ?? trip.scheduledArrival)}, {Math.round(trip.distanceKm)} km
                  </small>
                  <small className="outcome">{arrivalDelay(trip)}</small>
                </div>
                <RemoveButton trip={trip} onChanged={onChanged} />
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}

function TripCard({ trip, now, onChanged, onShowTrain }: { trip: Trip; now: number } & Pick<Props, 'onChanged' | 'onShowTrain'>) {
  const { headline, detail } = tripText(trip, now);
  const following = trip.live !== null && trip.stage !== 'UPCOMING';
  const delay = trip.live && delayLabel(trip.live.delayMs);
  return (
    <article className="trip" data-stage={trip.stage}>
      <header>
        <TrainIcon type={trip.trainType} />
        <div>
          <strong>{trip.trainName}</strong>
          <small>{trip.trainNumber}, {tripDate(trip.scheduledDeparture)}</small>
        </div>
      </header>
      <h2>{headline}</h2>
      {detail && <p>{detail}</p>}
      {delay && <p className={delay.late ? 'delay late' : 'delay'}>{delay.text}</p>}
      <ol className="trip-stops">
        <TripStop label="Board" name={trip.boarding.name} scheduled={trip.scheduledDeparture} expected={trip.actualDeparture ?? trip.expectedDeparture}
          platform={trip.live?.boardingPlatform ?? null} done={trip.stage === 'ON_BOARD'} />
        <TripStop label="Get off" name={trip.destination.name} scheduled={trip.scheduledArrival} expected={trip.expectedArrival}
          platform={trip.live?.destinationPlatform ?? null} done={false} />
      </ol>
      {trip.live?.boardingPlatform && trip.stage !== 'ON_BOARD' && (
        <p className="muted">Platforms can change. Check the station boards.</p>
      )}
      <div className="actions">
        {following && <button className="primary" onClick={() => onShowTrain(trip)}>See on map</button>}
        <RemoveButton trip={trip} onChanged={onChanged} />
      </div>
    </article>
  );
}

interface TripStopProps {
  label: string;
  name: string;
  scheduled: number;
  expected: number;
  platform: string | null;
  done: boolean;
}

function TripStop({ label, name, scheduled, expected, platform, done }: TripStopProps) {
  const [planned, now] = [clockTime(scheduled), clockTime(expected)];
  return (
    <li data-done={done}>
      <span><small>{label}</small>{name}{platform && !done && <small>Platform {platform}</small>}</span>
      <span className="stop-time">
        {planned !== now && <s aria-label={`Scheduled ${planned}`}>{planned}</s>}
        <span>{now}</span>
      </span>
    </li>
  );
}

/** Asks once more before deleting, because a past trip can't be added again. */
function RemoveButton({ trip, onChanged }: { trip: Trip; onChanged: () => void }) {
  const [asking, setAsking] = useState(false);
  const [failed, setFailed] = useState(false);

  async function remove() {
    try {
      await removeTrip(trip.id);
      onChanged();
    } catch {
      setAsking(false);
      setFailed(true);
    }
  }

  if (!asking) {
    return (
      <button className="quiet" aria-label={`Remove trip to ${trip.destination.name}`} onClick={() => setAsking(true)}>
        {failed ? 'Try removing again' : 'Remove'}
      </button>
    );
  }
  return (
    <span className="confirm">
      <button className="danger" onClick={remove}>Remove trip</button>
      <button className="quiet" onClick={() => setAsking(false)}>Keep</button>
    </span>
  );
}
