import { useCallback } from 'react';
import { fetchBoard, type BoardTrain } from '../api/stations';
import { useLoaded } from '../explore/useLoaded';
import { TrainIcon } from '../icons/TrainIcon';
import { clockTime, delayLabel } from '../tracking/format';

const UPDATE_MS = 30_000;

/** What's arriving and leaving at one station. */
export function StationPage({ code, onSelect }: { code: string; onSelect: (number: string) => void }) {
  const load = useCallback((signal: AbortSignal) => fetchBoard(code, signal), [code]);
  const { data, failed } = useLoaded(load, UPDATE_MS);
  if (!data) return <p className="muted" role="status">{failed ? "Can't load this station right now. Trying again…" : 'Loading station…'}</p>;

  return (
    <>
      <div className="station-board">
        <h1>{data.station.name}</h1>
        <p>{data.station.code}, {clockTime(data.asOf)}</p>
      </div>
      {failed && <p className="notice" role="status">Can't update right now. Trying again…</p>}
      {data.trains.length === 0 && <p className="muted section-title">No trains in the next few hours.</p>}
      <ul className="nearby board-list">
        {data.trains.map((train) => (
          <li key={`${train.number}-${train.scheduledArrival ?? train.scheduledDeparture}`} data-status={train.status}>
            <button onClick={() => onSelect(train.number)}>
              <TrainIcon type={train.type} />
              <span>
                <strong>{direction(train)}</strong>
                <small>{train.name} ({train.number})</small>
                <Status train={train} />
              </span>
              <span className="away">
                <Time train={train} />
                {train.platform && train.status !== 'DEPARTED' && train.status !== 'CANCELLED' && <small>Platform {train.platform}</small>}
              </span>
            </button>
          </li>
        ))}
      </ul>
      <p className="muted">Platforms can change at the last minute. Check the boards at the station.</p>
    </>
  );
}

function direction({ from, to, expectedDeparture }: BoardTrain): string {
  if (expectedDeparture === null) return from ? `From ${from}` : 'Ends here';
  return to ? `To ${to}` : 'Destination not known';
}

const scheduled = (train: BoardTrain) => train.scheduledArrival ?? train.scheduledDeparture!;
const expected = (train: BoardTrain) => train.expectedArrival ?? train.expectedDeparture!;

function Time({ train }: { train: BoardTrain }) {
  const [planned, now] = [clockTime(scheduled(train)), clockTime(expected(train))];
  if (train.status === 'CANCELLED') return <s>{planned}</s>;
  return <b>{planned !== now && <><s aria-label={`Scheduled ${planned}`}>{planned}</s>{' '}</>}{now}</b>;
}

function Status({ train }: { train: BoardTrain }) {
  const starts = train.scheduledArrival === null;
  switch (train.status) {
    case 'CANCELLED': return <small className="delay late">Cancelled</small>;
    case 'DEPARTED': return <small>Left at {clockTime(train.expectedDeparture ?? expected(train))}</small>;
    case 'AT_STATION': return <small className="running">{train.expectedDeparture === null ? 'Arrived' : 'At the station now'}</small>;
    case 'SCHEDULED': return <small>{starts ? 'Starts here' : 'By the timetable'}</small>;
    case 'EXPECTED': {
      const delay = delayLabel(expected(train) - scheduled(train));
      return <small className={delay.late ? 'delay late' : 'delay'}>{delay.text}</small>;
    }
  }
}
