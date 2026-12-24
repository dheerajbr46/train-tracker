import type { PositionUpdate, TrainDetails } from '../api/trains';
import { TrainIcon } from '../icons/TrainIcon';
import { TRAIN_TYPES } from '../icons/trainTypes';
import { clockTime, delayLabel, duration, haltLabel, trustLabel } from '../tracking/format';
import { APPROACHING_MS } from '../tracking/stationLabel';

interface Props {
  details: TrainDetails;
  update: PositionUpdate | null;
  connected: boolean;
}

export function TrainPanel({ details, update, connected }: Props) {
  return (
    <>
      <header className="panel-header">
        <TrainIcon type={details.type} />
        <div>
          <h1>{details.name}</h1>
          <p className="muted">{details.number}, {TRAIN_TYPES[details.type].label}</p>
        </div>
      </header>
      {update ? <LiveStatus details={details} update={update} connected={connected} /> : <p className="muted">Waiting for a position. This train may not be running right now.</p>}
    </>
  );
}

function LiveStatus({ details, update, connected }: Props & { update: PositionUpdate }) {
  const delay = delayLabel(update.delayMs);
  return (
    <>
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
      <StopList details={details} update={update} />
      {details.simulated && (
        <p className="muted">
          Demo data: this train, its times and its route line are made up.
          {update.clockRate !== 1 && ` Time runs ${update.clockRate}× faster than real life.`}
        </p>
      )}
    </>
  );
}

/** The one thing most people open the app for, styled like the yellow name board on a platform. */
function StationBoard({ details, update }: { details: TrainDetails; update: PositionUpdate }) {
  const last = details.stops.length - 1;
  const nextStop = details.stops[update.nextStopIndex]!;
  const nextTime = update.stops[update.nextStopIndex]!;

  let caption = nextTime.expectedArrival - update.asOf <= APPROACHING_MS ? 'Approaching' : 'Next stop';
  let shown = update.nextStopIndex;
  let station = nextStop.name;
  let detail = `${clockTime(nextTime.expectedArrival)}, in ${duration(nextTime.expectedArrival - update.asOf)}`;

  if (update.status === 'NOT_STARTED') {
    const departure = update.stops[0]!.expectedDeparture;
    caption = 'Starts from';
    shown = 0;
    station = details.stops[0]!.name;
    detail = `${clockTime(departure)}, in ${duration(departure - update.asOf)}`;
  } else if (update.status === 'AT_STATION') {
    const here = update.nextStopIndex - 1;
    caption = 'Now at';
    shown = here;
    station = details.stops[here]!.name;
    detail = `Leaves about ${clockTime(update.stops[here]!.expectedDeparture)}`;
  } else if (update.status === 'ARRIVED') {
    caption = 'Arrived at';
    shown = last;
    station = details.stops[last]!.name;
    detail = `at ${clockTime(update.stops[last]!.expectedArrival)}`;
  }

  const { platform } = update.stops[shown]!;
  const halt = haltLabel(update.stops[shown]!);
  return (
    <section>
      <div className="station-board">
        <p>{caption}</p>
        <h2>{station}</h2>
        <p className="board-time">{detail}</p>
        {update.status !== 'ARRIVED' && (platform || halt) && (
          <dl className="board-facts">
            {platform && <div><dt>Platform</dt><dd>{platform}</dd></div>}
            {halt && <div><dt>Stops for</dt><dd>{halt}</dd></div>}
          </dl>
        )}
      </div>
      {update.status !== 'ARRIVED' && platform && (
        <p className="platform-warning">
          Platforms can change at the last minute. Check the station boards and announcements.
        </p>
      )}
    </section>
  );
}

function StopList({ details, update }: { details: TrainDetails; update: PositionUpdate }) {
  const arrived = update.status === 'ARRIVED';
  return (
    <ol className="stops" aria-label="All stops">
      {details.stops.map((stop, index) => {
        const time = update.stops[index]!;
        const halt = haltLabel(time);
        const first = index === 0;
        const passed = arrived || (index < update.nextStopIndex && update.status !== 'NOT_STARTED');
        const next = !arrived && index === update.nextStopIndex;
        const scheduled = clockTime(first ? time.scheduledDeparture : time.scheduledArrival);
        const expected = clockTime(first ? time.expectedDeparture : time.expectedArrival);
        return (
          <li key={stop.code} data-state={passed ? 'passed' : next ? 'next' : 'ahead'} aria-current={next ? 'step' : undefined}>
            <span>
              {stop.name}
              {!passed && <small>{[time.platform && `Platform ${time.platform}`, halt && `stops for ${halt}`].filter(Boolean).join(', ')}</small>}
            </span>
            <span className="stop-time">
              {!passed && scheduled !== expected && <s aria-label={`Scheduled ${scheduled}`}>{scheduled}</s>}
              {/* Real passing times are not recorded yet, so passed stops show the timetable. */}
              <span>{passed ? scheduled : expected}</span>
            </span>
          </li>
        );
      })}
    </ol>
  );
}
