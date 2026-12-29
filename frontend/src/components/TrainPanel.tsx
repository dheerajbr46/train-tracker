import { useCallback, useState } from 'react';
import { fetchIncoming, type PositionUpdate, type StopTime, type TrainDetails } from '../api/trains';
import type { Trip } from '../api/trips';
import { useLoaded } from '../explore/useLoaded';
import { TrainIcon } from '../icons/TrainIcon';
import { TRAIN_TYPES } from '../icons/trainTypes';
import { clockTime, delayLabel, duration, haltLabel, trustLabel } from '../tracking/format';
import { APPROACHING_MS, currentStop } from '../tracking/stationLabel';
import { AddTrip } from './AddTrip';
import { Fares } from './Fares';
import { LateStartNote } from './LateStartNote';
import { UsualDelay } from './UsualDelay';

interface Props {
  details: TrainDetails;
  update: PositionUpdate | null;
  connected: boolean;
  /** The traveller's own trip on this train, if they saved one. */
  trip: Trip | null;
  onTripSaved: () => void;
  onShowTrain: (number: string) => void;
  onShowStation: (code: string) => void;
}

const INCOMING_EVERY_MS = 60_000;
const LATE_MS = 15 * 60_000;

export function TrainPanel(props: Props) {
  const { details, update, trip, onTripSaved } = props;
  const [adding, setAdding] = useState(false);
  return (
    <>
      <header className="panel-header">
        <TrainIcon type={details.type} />
        <div>
          <h1>{details.name}</h1>
          <p className="muted">{details.number}, {TRAIN_TYPES[details.type].label}</p>
        </div>
      </header>
      {adding ? (
        <AddTrip train={details} onSaved={onTripSaved} onCancel={() => setAdding(false)} />
      ) : (
        !trip && <button className="add-trip-button" onClick={() => setAdding(true)}>Add to my trips</button>
      )}
      {update ? <LiveStatus {...props} update={update} /> : <p className="muted">Waiting for a position. This train may not be running right now.</p>}
      <UsualDelay number={details.number} simulated={details.simulated} />
      <Fares train={details} initialFrom={trip?.boarding.code} initialTo={trip?.destination.code} />
    </>
  );
}

function LiveStatus({ details, update, connected, trip, onShowTrain, onShowStation }: Props & { update: PositionUpdate }) {
  const origin = update.stops[0]!;
  const started = update.status !== 'NOT_STARTED';
  const startedLate = origin.expectedDeparture - origin.scheduledDeparture >= LATE_MS;
  const delay = delayLabel(update.delayMs);
  return (
    <>
      {details.simulated && update.clockRate !== 1 && <p className="demo-clock">Demo time <b>{clockTime(update.asOf)}</b></p>}
      <StationBoard details={details} update={update} />
      <div className="facts">
        <span className={delay.late ? 'delay late' : 'delay'}>{delay.text}</span>
        {update.status === 'RUNNING' && <span>About {Math.round(update.speedKmph)} km/h</span>}
      </div>
      {(update.status !== 'ARRIVED' || !connected) && (
        <p className="trust" data-quality={connected ? update.quality : 'OFFLINE'}>
          {connected ? trustLabel(update) : 'Connection lost, reconnecting…'}
        </p>
      )}
      {update.status !== 'ARRIVED' && (!started || startedLate) && (
        <Incoming number={details.number} started={started} onShowTrain={onShowTrain} />
      )}
      <StopList details={details} update={update} trip={trip} onShowStation={onShowStation} />
      {details.simulated && (
        <p className="muted">
          Demo data: this train, its times and its route line are made up.
          {update.clockRate !== 1 && ` Time runs ${update.clockRate}× faster than real life.`}
        </p>
      )}
    </>
  );
}

/** Shows nothing unless there's a late train to blame. */
function Incoming({ number, started, onShowTrain }: { number: string; started: boolean; onShowTrain: Props['onShowTrain'] }) {
  const load = useCallback((signal: AbortSignal) => fetchIncoming(number, signal), [number]);
  const { data } = useLoaded(load, INCOMING_EVERY_MS);
  if (!data || data.likelyStart - data.scheduledStart < LATE_MS) return null;
  return <LateStartNote late={data} started={started} onShowTrain={onShowTrain} />;
}

/** The one thing most people open the app for, styled like the yellow name board on a platform. */
function StationBoard({ details, update }: { details: TrainDetails; update: PositionUpdate }) {
  const index = currentStop(update);
  const stop = update.stops[index]!;
  const { caption, countdown, timeLabel, time } = boardText(update, stop);
  const halt = haltLabel(stop);
  const arrived = update.status === 'ARRIVED';
  const platform = arrived ? null : stop.platform;

  return (
    <section>
      <div className="station-board">
        <p>{caption}</p>
        <h2>{details.stops[index]!.name}</h2>
        {countdown && <p className="countdown">{countdown}</p>}
        <dl className="board-facts">
          <div><dt>{timeLabel}</dt><dd>{clockTime(time)}</dd></div>
          {platform && <div><dt>Platform</dt><dd>{platform}</dd></div>}
          {!arrived && halt && <div><dt>Stops for</dt><dd>{halt}</dd></div>}
        </dl>
      </div>
      {platform && (
        <p className="platform-warning">
          Platforms can change at the last minute. Check the station boards and announcements.
        </p>
      )}
    </section>
  );
}

function boardText(update: PositionUpdate, stop: StopTime) {
  const { status, asOf } = update;
  if (status === 'ARRIVED') {
    return { caption: 'Arrived at', countdown: null, timeLabel: 'Arrived', time: stop.expectedArrival };
  }
  if (status === 'NOT_STARTED' && asOf - stop.scheduledDeparture >= 60_000) {
    // Nobody knows when it will leave, so the only honest time is the one it missed.
    return { caption: 'Still waiting at', countdown: "Hasn't started yet", timeLabel: 'Was due at', time: stop.scheduledDeparture };
  }
  if (status === 'AT_STATION' || status === 'NOT_STARTED') {
    const wait = stop.expectedDeparture - asOf;
    return {
      caption: status === 'AT_STATION' ? 'Now at' : 'Starts from',
      countdown: wait < 60_000 ? 'Leaving soon' : `Leaves in ${duration(wait)}`,
      timeLabel: 'Leaves',
      time: stop.expectedDeparture,
    };
  }
  const wait = stop.expectedArrival - asOf;
  return {
    caption: wait <= APPROACHING_MS ? 'Approaching' : 'Next stop',
    countdown: wait < 60_000 ? 'Arriving now' : `in ${duration(wait)}`,
    timeLabel: 'Arrives',
    time: stop.expectedArrival,
  };
}

function StopList({ details, update, trip, onShowStation }: { details: TrainDetails; update: PositionUpdate } & Pick<Props, 'trip' | 'onShowStation'>) {
  const arrived = update.status === 'ARRIVED';
  const changed = !arrived && Math.abs(update.delayMs) >= 60_000;
  return (
    <>
      {changed && <p className="muted">Crossed-out times are the original timetable.</p>}
      <ol className="stops" aria-label="All stops">
        {details.stops.map((stop, index) => {
          const time = update.stops[index]!;
          const halt = haltLabel(time);
          const first = index === 0;
          const passed = arrived || (index < update.nextStopIndex && update.status !== 'NOT_STARTED');
          // Without a recorded time, a passed stop can only show the timetable.
          const known = !passed || time.recorded;
          const next = !arrived && index === update.nextStopIndex;
          const scheduled = clockTime(first ? time.scheduledDeparture : time.scheduledArrival);
          const expected = clockTime(first ? time.expectedDeparture : time.expectedArrival);
          return (
            <li key={stop.code} data-state={passed ? 'passed' : next ? 'next' : 'ahead'} aria-current={next ? 'step' : undefined}>
              <span>
                <button className="stop-name" onClick={() => onShowStation(stop.code)}>{stop.name}</button>
                {stop.code === trip?.boarding.code && <b className="my-stop">You board here</b>}
                {stop.code === trip?.destination.code && <b className="my-stop">You get off here</b>}
                {!passed && <small>{[time.platform && `Platform ${time.platform}`, halt && `stops for ${halt}`].filter(Boolean).join(', ')}</small>}
              </span>
              <span className="stop-time">
                {known && scheduled !== expected && <s aria-label={`Scheduled ${scheduled}`}>{scheduled}</s>}
                <span>{known ? expected : scheduled}</span>
              </span>
            </li>
          );
        })}
      </ol>
    </>
  );
}
