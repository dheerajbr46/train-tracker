import { useCallback, useState } from 'react';
import { fetchTrainsBetween } from '../api/stations';
import type { Place } from '../api/trips';
import { useLoaded } from '../explore/useLoaded';
import { TrainIcon } from '../icons/TrainIcon';
import { clockTime, delayLabel, duration } from '../tracking/format';
import { rupees } from '../tracking/money';
import { tripDate } from '../trips/tripText';

const SHOWN = 5;

interface Props {
  from: Place;
  to: Place;
  /** When the traveller wanted to leave. */
  around: number;
  /** The train that let the traveller down. */
  except: string;
  onSelect: (number: string) => void;
}

/** Other ways to make the same journey, soonest arrival first. */
export function OtherTrains({ from, to, around, except, onSelect }: Props) {
  const load = useCallback((signal: AbortSignal) => fetchTrainsBetween(from.code, to.code, around, signal), [from.code, to.code, around]);
  const { data, failed } = useLoaded(load);
  const [all, setAll] = useState(false);
  if (!data) return <p className="muted" role="status">{failed ? "Can't look for other trains right now." : 'Looking for other trains…'}</p>;

  const trains = data.trains.filter((train) => train.number !== except);
  return (
    <section className="other-trains">
      <h3>Other trains to {to.name}</h3>
      {trains.length === 0 && <p className="muted">No other direct train around that time.</p>}
      <ul className="nearby">
        {trains.slice(0, all ? undefined : SHOWN).map((train) => {
          const late = train.delayMs ?? 0;
          return (
            <li key={`${train.number}-${train.departure}`}>
              <button onClick={() => onSelect(train.number)}>
                <TrainIcon type={train.type} />
                <span>
                  <strong>{clockTime(train.departure + late)} to {clockTime(train.arrival + late)}</strong>
                  <small>{train.name} ({train.number})</small>
                  <small>
                    {tripDate(train.departure)}, {duration(train.arrival - train.departure)}
                    {train.delayMs !== null && `, ${delayLabel(train.delayMs).text.toLowerCase()}`}
                  </small>
                </span>
                {train.fromRupees !== null && <span className="away"><small>from about</small>{rupees(train.fromRupees)}</span>}
              </button>
            </li>
          );
        })}
      </ul>
      {!all && trains.length > SHOWN && <button className="more" onClick={() => setAll(true)}>Show all {trains.length}</button>}
      {trains.length > 0 && <p className="muted">Check for free seats on IRCTC before you go. General coaches need no booking.</p>}
    </section>
  );
}
