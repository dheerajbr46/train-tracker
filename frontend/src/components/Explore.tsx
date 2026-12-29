import { useCallback, useEffect, useState } from 'react';
import {
  fetchDirectory, fetchDisruptions, fetchOverview, type DirectoryTrain, type Disruption, type Overview,
} from '../api/explore';
import { useLoaded } from '../explore/useLoaded';
import { TrainIcon } from '../icons/TrainIcon';
import { TRAIN_GROUPS, typesIn, type TrainFilter } from '../icons/trainGroups';
import { TRAIN_TYPES, type TrainType } from '../icons/trainTypes';
import { duration } from '../tracking/format';
import { rupees } from '../tracking/money';

const OVERVIEW_EVERY_MS = 30_000;
const DISRUPTIONS_SHOWN = 4;

interface Props {
  filter: TrainFilter;
  onFilter: (filter: TrainFilter) => void;
  onSelect: (number: string) => void;
  replayState: 'closed' | 'loading' | 'open' | 'empty' | 'failed';
  onReplay: () => void;
}

const count = (value: number) => value.toLocaleString('en-IN');

/** Every train in the country: what's running, what's cancelled, and all the rest. */
export function Explore({ filter, onFilter, onSelect, replayState, onReplay }: Props) {
  const { data: overview, failed } = useLoaded(fetchOverview, OVERVIEW_EVERY_MS);

  return (
    <>
      <h1 className="home-title">All of India</h1>
      {overview ? (
        <p className="big-count">
          <strong>{count(overview.running)}</strong> trains running now, out of {count(overview.total)}
        </p>
      ) : (
        <p className="muted" role="status">{failed ? "Can't load trains right now. Trying again…" : 'Counting trains…'}</p>
      )}
      <button className="replay-button" onClick={onReplay} disabled={replayState === 'loading' || replayState === 'open'}>
        {replayState === 'loading' ? 'Loading…' : replayState === 'open' ? 'Playing on the map' : 'Replay the last 24 hours'}
      </button>
      {replayState === 'empty' && (
        <p className="notice" role="status">Nothing to replay yet. It builds up while the map is open, so look again in half an hour.</p>
      )}
      {replayState === 'failed' && <p className="notice" role="status">Couldn't load the replay. Try again in a moment.</p>}
      {overview && <Kinds overview={overview} filter={filter} onFilter={onFilter} />}
      <Disruptions onSelect={onSelect} />
      <AllTrains key={typesIn(filter).join()} filter={filter} onSelect={onSelect} />
    </>
  );
}

function Kinds({ overview, filter, onFilter }: { overview: Overview; filter: TrainFilter; onFilter: Props['onFilter'] }) {
  const byType = new Map(overview.types.map((entry) => [entry.type, entry]));
  const groups = TRAIN_GROUPS.map((group) => ({
    ...group,
    running: group.types.reduce((sum, type) => sum + (byType.get(type)?.running ?? 0), 0),
  }));
  const most = Math.max(1, ...groups.map((group) => group.running));

  return (
    <section>
      <h2 className="section-title">Running now, by kind</h2>
      <ul className="kinds">
        {groups.map((group) => {
          const open = filter?.group === group.id;
          return (
            <li key={group.id}>
              <button className="kind" aria-expanded={open} onClick={() => onFilter(open ? null : { group: group.id })}>
                <span>{group.label}</span>
                <b>{count(group.running)}</b>
                <i className="bar" style={{ width: `${(group.running / most) * 100}%`, background: group.uiColor }} />
              </button>
              {open && (
                <ul className="subkinds">
                  {group.types.filter((type) => byType.has(type)).map((type) => (
                    <li key={type}>
                      <button
                        aria-pressed={filter.type === type}
                        onClick={() => onFilter({ group: group.id, type: filter.type === type ? undefined : type })}
                      >
                        <TrainIcon type={type} />
                        <span>{TRAIN_TYPES[type].label}</span>
                        <b>{count(byType.get(type)!.running)}</b>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </li>
          );
        })}
      </ul>
      <p className="muted">Choose a kind to see only those trains on the map.</p>
    </section>
  );
}

const KIND_LABELS: Record<Disruption['kind'], string> = {
  CANCELLED: 'Cancelled',
  PARTLY_CANCELLED: 'Partly cancelled',
  DIVERTED: 'Diverted',
  RESCHEDULED: 'Rescheduled',
  OTHER: 'Changed',
};
const dayFormat = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', timeZone: 'UTC' });

function Disruptions({ onSelect }: { onSelect: Props['onSelect'] }) {
  const { data, failed } = useLoaded(fetchDisruptions);
  const [all, setAll] = useState(false);
  if (!data) return failed ? <p className="muted section-title">Can't load cancellations right now.</p> : null;

  return (
    <section>
      <h2 className="section-title">Cancelled and changed trains</h2>
      {data.length === 0 && <p className="muted">None reported around today.</p>}
      <ul className="disruptions">
        {data.slice(0, all ? undefined : DISRUPTIONS_SHOWN).map((train, index) => (
          <li key={`${train.number}-${train.startDate}-${index}`}>
            <button onClick={() => onSelect(train.number)}>
              <span className="badge" data-kind={train.kind}>
                {KIND_LABELS[train.kind]}{train.startDate && `, ${dayFormat.format(new Date(train.startDate))}`}
              </span>
              <strong>{train.name}</strong>
              <small>{[train.number, route(train), train.message].filter(Boolean).join('. ')}</small>
            </button>
          </li>
        ))}
      </ul>
      {!all && data.length > DISRUPTIONS_SHOWN && (
        <button className="more" onClick={() => setAll(true)}>Show all {count(data.length)}</button>
      )}
    </section>
  );
}

/** The timetable, a page at a time. */
function AllTrains({ filter, onSelect }: { filter: TrainFilter; onSelect: Props['onSelect'] }) {
  const [runningOnly, setRunningOnly] = useState(false);
  const [pages, setPages] = useState<DirectoryTrain[][]>([]);
  const [page, setPage] = useState(0);
  const typeList = typesIn(filter).join();
  const load = useCallback(
    (signal: AbortSignal) =>
      fetchDirectory(typeList ? (typeList.split(',') as TrainType[]) : [], runningOnly, page, signal)
        .then((directory) => ({ page, directory })),
    [typeList, runningOnly, page],
  );
  const { data, failed } = useLoaded(load);

  useEffect(() => {
    if (data) setPages((before) => [...before.slice(0, data.page), data.directory.trains]);
  }, [data]);

  const trains = pages.flat();
  const total = data?.directory.total ?? 0;

  return (
    <section>
      <h2 className="section-title">
        {filter?.type ? TRAIN_TYPES[filter.type].label : filter ? TRAIN_GROUPS.find((g) => g.id === filter.group)!.label : 'Every train'}
      </h2>
      <div className="tabs" role="group" aria-label="Which trains to list">
        {[false, true].map((running) => (
          <button
            key={String(running)}
            aria-pressed={runningOnly === running}
            onClick={() => {
              setRunningOnly(running);
              setPage(0);
            }}
          >
            {running ? 'Running now' : 'All'}
          </button>
        ))}
      </div>
      {data && <p className="muted" role="status">{total === 0 ? 'None right now.' : `${count(total)} ${total === 1 ? 'train' : 'trains'}`}</p>}
      {failed && <p className="muted" role="status">Can't load the list right now.</p>}
      <ul className="nearby">
        {trains.map((train) => (
          <li key={train.number}>
            <button onClick={() => onSelect(train.number)}>
              <TrainIcon type={train.type} />
              <span>
                <strong>{train.name}</strong>
                <small>{[train.number, route(train)].filter(Boolean).join(', ')}</small>
                <small>
                  {train.running && <b className="running">Running now</b>}
                  {!train.running && train.km && `${count(Math.round(train.km))} km`}
                  {!train.running && train.minutes && ` in ${duration(train.minutes * 60_000)}`}
                </small>
              </span>
              {train.fromRupees !== null && (
                <span className="away"><small>from about</small>{rupees(train.fromRupees)}</span>
              )}
            </button>
          </li>
        ))}
      </ul>
      {trains.length < total && <button className="more" onClick={() => setPage(pages.length)}>Show more</button>}
      {trains.some((train) => train.fromRupees !== null) && (
        <p className="muted">Prices are typical ones for the whole route in the cheapest class, not quotes.</p>
      )}
    </section>
  );
}

const route = ({ from, to }: { from: string | null; to: string | null }) => (from && to ? `${from} to ${to}` : null);
