import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react';
import { TrainIcon } from '../icons/TrainIcon';
import { TRAIN_TYPES } from '../icons/trainTypes';
import { searchStations, type Station } from '../api/stations';
import { searchTrains, type TrainSummary } from '../api/trains';

const SEARCH_DELAY_MS = 150;

type Result = { station: Station } | { train: TrainSummary };

interface Props {
  onSelect: (number: string) => void;
  onSelectStation: (code: string) => void;
}

export function TrainSearch({ onSelect, onSelectStation }: Props) {
  const input = useRef<HTMLInputElement>(null);
  const [query, setQuery] = useState('');
  const [open, setOpen] = useState(false);
  const [results, setResults] = useState<Result[] | null>(null);
  const [failed, setFailed] = useState(false);
  const [active, setActive] = useState(0);
  const listId = useId();

  useEffect(() => {
    if (!open) return;
    const abort = new AbortController();
    const timer = setTimeout(() => {
      Promise.all([
        query.trim().length < 2 ? [] : searchStations(query, abort.signal),
        searchTrains(query, abort.signal),
      ])
        .then(([stations, trains]) => {
          setResults([...stations.map((station) => ({ station })), ...trains.map((train) => ({ train }))]);
          setFailed(false);
          setActive(0);
        })
        .catch(() => {
          if (!abort.signal.aborted) setFailed(true);
        });
    }, SEARCH_DELAY_MS);
    return () => {
      clearTimeout(timer);
      abort.abort();
    };
  }, [query, open]);

  useEffect(() => {
    document.getElementById(`${listId}-${active}`)?.scrollIntoView({ block: 'nearest' });
  }, [active, listId]);

  function select(result: Result) {
    if ('station' in result) onSelectStation(result.station.code);
    else onSelect(result.train.number);
    setQuery('');
    setOpen(false);
    input.current?.blur();
  }

  function onKeyDown(event: KeyboardEvent) {
    const count = results?.length ?? 0;
    if (event.key === 'Escape') setOpen(false);
    if (count === 0) return;
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      setActive((index) => (index + (event.key === 'ArrowDown' ? 1 : count - 1)) % count);
    }
    if (event.key === 'Enter' && open) select(results![active]!);
  }

  const message = failed
    ? "Can't reach the server. Check that the backend is running."
    : results?.length === 0
      ? `No trains or stations match "${query}".`
      : null;

  return (
    <div className="search">
      <input
        ref={input}
        type="search"
        role="combobox"
        aria-label="Search trains and stations"
        aria-expanded={open}
        aria-controls={listId}
        aria-activedescendant={open && results?.length ? `${listId}-${active}` : undefined}
        autoComplete="off"
        placeholder="Train number, name or station"
        value={query}
        onChange={(event) => {
          setQuery(event.target.value);
          setOpen(true);
        }}
        onFocus={() => setOpen(true)}
        onBlur={() => setOpen(false)}
        onKeyDown={onKeyDown}
      />
      {open && (message || results) && (
        <div className="search-results">
          {message && <p role="status">{message}</p>}
          <ul id={listId} role="listbox" aria-label="Trains and stations">
            {!failed &&
              results?.map((result, index) => (
                <li
                  key={'station' in result ? `station-${result.station.code}` : result.train.number}
                  id={`${listId}-${index}`}
                  role="option"
                  aria-selected={index === active}
                  onPointerDown={(event) => event.preventDefault()}
                  onClick={() => select(result)}
                >
                  {'station' in result ? <StationResult station={result.station} /> : <TrainResult train={result.train} />}
                </li>
              ))}
          </ul>
        </div>
      )}
    </div>
  );
}

function TrainResult({ train }: { train: TrainSummary }) {
  return (
    <>
      <TrainIcon type={train.type} />
      <span>
        <strong>{train.name}</strong>
        <small>{train.number}, {train.from && train.to ? `${train.from} to ${train.to}` : TRAIN_TYPES[train.type].label}</small>
      </span>
    </>
  );
}

function StationResult({ station }: { station: Station }) {
  return (
    <>
      <span className="station-code">{station.code}</span>
      <span><strong>{station.name}</strong><small>Station, arrivals and departures</small></span>
    </>
  );
}
