import type { LateStart } from '../api/trains';
import { TrainIcon } from '../icons/TrainIcon';
import { clockTime, duration } from '../tracking/format';

interface Props {
  late: LateStart;
  /** True once this train has left its first station. */
  started: boolean;
  onShowTrain: (number: string) => void;
}

/** Why a train will probably start late, or did: its coaches are still coming in as another train. */
export function LateStartNote({ late, started, onShowTrain }: Props) {
  const incomingDelay = late.expectedArrival - late.scheduledArrival;
  return (
    <section className="late-start">
      <h3>
        {started ? 'Why it started late' : `Will probably start ${duration(late.likelyStart - late.scheduledStart)} late`}
      </h3>
      <p>
        {late.arrived ? 'The train that likely became this one arrived' : 'The train that likely becomes this one is running'}{' '}
        <b>{duration(incomingDelay)} late</b>.
        {!started && <> It may leave {late.station} around <b>{clockTime(late.likelyStart)}</b> instead of {clockTime(late.scheduledStart)}.</>}
      </p>
      <button onClick={() => onShowTrain(late.number)}>
        <TrainIcon type={late.type} />
        <span>
          <strong>{late.name}</strong>
          <small>{late.number}, from {late.from}</small>
          <small>
            {late.arrived
              ? `Reached ${late.station} at ${clockTime(late.expectedArrival)}`
              : `${late.nextStation ? `Next stop ${late.nextStation}. ` : ''}Due at ${late.station} at ${clockTime(late.expectedArrival)}`}
          </small>
        </span>
      </button>
      {!started && <p className="muted">This is a good guess, not an announcement. The railways can use another train, so keep checking.</p>}
    </section>
  );
}
