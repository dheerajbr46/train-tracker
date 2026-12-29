import { useState } from 'react';
import { removeTrip, setReminder, shareTrip, stopSharing, type Trip, type Trips } from '../api/trips';
import { TrainIcon } from '../icons/TrainIcon';
import { clockTime, delayLabel } from '../tracking/format';
import { claimsNow } from '../trips/claims';
import { arrivalDelay, isPast, tripDate, tripText } from '../trips/tripText';
import { AlertsSwitch } from './AlertsSwitch';
import { Claims } from './Claims';
import { LateStartNote } from './LateStartNote';
import { OtherTrains } from './OtherTrains';

const HOUR = 3_600_000;
const ALERTS_SHOWN = 3;

interface Props {
  saved: Trips | null;
  failed: boolean;
  onChanged: () => void;
  onShowTrain: (number: string) => void;
}

export function MyTrips({ saved, failed, onChanged, onShowTrain }: Props) {
  if (!saved) {
    return <p className="muted" role="status">{failed ? "Can't load your trips right now. Trying again…" : 'Loading your trips…'}</p>;
  }
  const active = saved.trips.filter((trip) => !isPast(trip, saved.asOf));
  const history = saved.trips.filter((trip) => isPast(trip, saved.asOf)).reverse();

  return (
    <>
      {failed && <p className="notice" role="status">Can't update your trips right now. Trying again…</p>}
      {saved.trips.length === 0 && (
        <div className="empty">
          <h1>No trips yet</h1>
          <p>Open the train you're taking and choose <b>Add to my trips</b>. You'll see here when it reaches your station, and then your destination.</p>
        </div>
      )}
      {active.length > 0 && <AlertsSwitch />}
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
                    {tripDate(trip.scheduledDeparture)}
                    {trip.stage === 'COMPLETED' && (
                      <>
                        , {clockTime(trip.actualDeparture ?? trip.scheduledDeparture)} to{' '}
                        {clockTime(trip.actualArrival ?? trip.scheduledArrival)}, {Math.round(trip.distanceKm)} km
                      </>
                    )}
                  </small>
                  <small className="outcome">{arrivalDelay(trip)}</small>
                </div>
                <RemoveButton trip={trip} onChanged={onChanged} />
              </li>
            ))}
          </ul>
        </section>
      )}
      <div className="actions trips-footer"><Claims now={[]} /></div>
    </>
  );
}

interface TripCardProps {
  trip: Trip;
  now: number;
  onShowTrain: (number: string) => void;
  /** Missing when somebody else's trip is shown, which can only be looked at. */
  onChanged?: () => void;
}

export function TripCard({ trip, now, onChanged, onShowTrain }: TripCardProps) {
  const { headline, detail } = tripText(trip, now);
  const [showOthers, setShowOthers] = useState(false);
  const cancelled = trip.stage === 'CANCELLED' || trip.change?.kind === 'CANCELLED';
  const following = trip.live !== null && trip.stage !== 'UPCOMING';
  const delay = trip.live && delayLabel(trip.live.delayMs);
  const claims = claimsNow(trip);
  const boarded = trip.stage === 'ON_BOARD';
  const inTrouble = cancelled || (!boarded && (trip.change !== null || trip.lateStart !== null
    || trip.expectedDeparture - trip.scheduledDeparture >= HOUR));

  return (
    <article className="trip" data-stage={cancelled ? 'CANCELLED' : trip.stage}>
      <header>
        <TrainIcon type={trip.trainType} />
        <div>
          <strong>{trip.trainName}</strong>
          <small>{trip.trainNumber}, {tripDate(trip.scheduledDeparture)}</small>
        </div>
      </header>
      <h2>{headline}</h2>
      {detail && <p>{detail}</p>}
      {delay && !cancelled && <p className={delay.late ? 'delay late' : 'delay'}>{delay.text}</p>}
      {trip.change && !cancelled && (
        <p className="notice">{CHANGES[trip.change.kind]}{trip.change.message && ` ${trip.change.message}.`} Check that it still stops where you need it.</p>
      )}
      <ol className="trip-stops">
        <TripStop label="Board" name={trip.boarding.name} scheduled={trip.scheduledDeparture} expected={trip.actualDeparture ?? trip.expectedDeparture}
          platform={trip.live?.boardingPlatform ?? null} done={boarded || cancelled}
          earliest={trip.stage === 'UPCOMING' && trip.live !== null && trip.expectedDeparture > trip.scheduledDeparture} />
        <TripStop label="Get off" name={trip.destination.name} scheduled={trip.scheduledArrival} expected={trip.expectedArrival}
          platform={trip.live?.destinationPlatform ?? null} done={cancelled} />
      </ol>
      {trip.live?.boardingPlatform && !boarded && <p className="muted">Platforms can change. Check the station boards.</p>}
      {trip.lateStart && !cancelled && <LateStartNote late={trip.lateStart} started={trip.stage !== 'UPCOMING'} onShowTrain={onShowTrain} />}
      {onChanged && <Alerts trip={trip} />}
      <div className="actions">
        {following && <button className="primary" onClick={() => onShowTrain(trip.trainNumber)}>See on map</button>}
        {onChanged && claims.length > 0 && <Claims now={claims} />}
        {!boarded && !showOthers && (
          <button className={inTrouble ? '' : 'quiet'} onClick={() => setShowOthers(true)}>Other trains</button>
        )}
        {onChanged && !cancelled && <ShareButton trip={trip} onChanged={onChanged} />}
        {onChanged && <RemoveButton trip={trip} onChanged={onChanged} />}
      </div>
      {showOthers && <OtherTrains from={trip.boarding} to={trip.destination} around={trip.scheduledDeparture} except={trip.trainNumber} onSelect={onShowTrain} />}
      {onChanged && !boarded && !cancelled && <Reminder trip={trip} onChanged={onChanged} />}
    </article>
  );
}

const CHANGES = {
  CANCELLED: 'Cancelled.',
  PARTLY_CANCELLED: "This train won't run its whole route.",
  DIVERTED: 'This train takes another route.',
  RESCHEDULED: 'This train leaves at another time.',
  OTHER: 'Something changed for this train.',
};

function Alerts({ trip }: { trip: Trip }) {
  const [all, setAll] = useState(false);
  if (trip.alerts.length === 0) return null;
  return (
    <section className="alerts">
      <h3>Alerts</h3>
      <ul>
        {trip.alerts.slice(0, all ? undefined : ALERTS_SHOWN).map((alert) => (
          <li key={`${alert.kind}-${alert.at}-${alert.title}`} data-kind={alert.kind}>
            <strong>{alert.title}</strong> <time>{clockTime(alert.at)}</time>
            <p>{alert.body}</p>
          </li>
        ))}
      </ul>
      {!all && trip.alerts.length > ALERTS_SHOWN && <button className="more" onClick={() => setAll(true)}>Show earlier alerts</button>}
    </section>
  );
}

const REMINDERS = [30, 45, 60, 90, 120, 180];

function Reminder({ trip, onChanged }: { trip: Trip; onChanged: () => void }) {
  const [failed, setFailed] = useState(false);
  async function change(value: string) {
    try {
      await setReminder(trip.id, value ? Number(value) : null);
      setFailed(false);
      onChanged();
    } catch {
      setFailed(true);
    }
  }
  return (
    <label className="reminder">
      Remind me to set off
      <select value={trip.leaveMinutes ?? ''} onChange={(event) => change(event.target.value)}>
        <option value="">Never</option>
        {REMINDERS.map((minutes) => (
          <option key={minutes} value={minutes}>{minutes < 60 ? `${minutes} min` : `${minutes / 60} h`} before the train</option>
        ))}
      </select>
      {failed && <small role="alert">Couldn't change it. Try again.</small>}
    </label>
  );
}

function ShareButton({ trip, onChanged }: { trip: Trip; onChanged: () => void }) {
  const [status, setStatus] = useState<string | null>(null);
  const [link, setLink] = useState<string | null>(null);

  async function share() {
    try {
      const url = await shareTrip(trip.id);
      onChanged();
      if (navigator.share) {
        await navigator.share({ title: `${trip.boarding.name} to ${trip.destination.name}`, text: `Follow my train, ${trip.trainName}`, url })
          .catch(() => {}); // Closing the share sheet isn't a failure.
      } else if (navigator.clipboard) {
        await navigator.clipboard.writeText(url);
        setStatus('Link copied. Anyone who has it can follow this trip.');
      } else {
        setLink(url);
      }
    } catch {
      setStatus("Couldn't share the trip. Try again in a moment.");
    }
  }

  async function stop() {
    try {
      await stopSharing(trip.id);
      setLink(null);
      setStatus('The link no longer works.');
      onChanged();
    } catch {
      setStatus("Couldn't stop sharing. Try again in a moment.");
    }
  }

  return (
    <>
      <button onClick={share}>{trip.shared ? 'Share again' : 'Share'}</button>
      {trip.shared && <button className="quiet" onClick={stop}>Stop sharing</button>}
      {status && <small className="share-status" role="status">{status}</small>}
      {link && <input className="share-status" readOnly value={link} aria-label="Link to this trip" onFocus={(event) => event.target.select()} />}
    </>
  );
}

interface TripStopProps {
  label: string;
  name: string;
  scheduled: number;
  expected: number;
  platform: string | null;
  done: boolean;
  /** True if the train still waits where it starts, so it can only be later than this. */
  earliest?: boolean;
}

function TripStop({ label, name, scheduled, expected, platform, done, earliest }: TripStopProps) {
  const [planned, now] = [clockTime(scheduled), clockTime(expected)];
  return (
    <li data-done={done}>
      <span><small>{label}</small>{name}{platform && !done && <small>Platform {platform}</small>}</span>
      <span className="stop-time">
        {planned !== now && <s aria-label={`Scheduled ${planned}`}>{planned}</s>}
        <span>{earliest && 'after '}{now}</span>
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
