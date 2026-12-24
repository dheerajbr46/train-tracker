import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react';
import { TrainIcon } from '../icons/TrainIcon';
import { TRAIN_TYPES } from '../icons/trainTypes';
import { searchTrains, type TrainSummary } from '../api/trains';

const SEARCH_DELAY_MS = 150;

export function TrainSearch({ onSelect }: { onSelect: (number: string) => void }) {
  const input = useRef<HTMLInputElement>(null);
  const [query, setQuery] = useState('');
  const [open, setOpen] = useState(false);
  const [results, setResults] = useState<TrainSummary[] | null>(null);
  const [failed, setFailed] = useState(false);
  const [active, setActive] = useState(0);
  const listId = useId();

  useEffect(() => {
    if (!open) return;
    const abort = new AbortController();
    const timer = setTimeout(() => {
      searchTrains(query, abort.signal)
        .then((found) => {
          setResults(found);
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

  function select(train: TrainSummary) {
    onSelect(train.number);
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
      ? `No trains match "${query}".`
      : null;

  return (
    <div className="search">
      <input
        ref={input}
        type="search"
        role="combobox"
        aria-label="Search trains"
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
          <ul id={listId} role="listbox" aria-label="Trains">
            {!failed &&
              results?.map((train, index) => (
                <li
                  key={train.number}
                  id={`${listId}-${index}`}
                  role="option"
                  aria-selected={index === active}
                  onPointerDown={(event) => event.preventDefault()}
                  onClick={() => select(train)}
                >
                  <TrainIcon type={train.type} />
                  <span>
                    <strong>{train.name}</strong>
                    <small>
                      {train.number}, {train.from && train.to ? `${train.from} to ${train.to}` : TRAIN_TYPES[train.type].label}
                    </small>
                  </span>
                </li>
              ))}
          </ul>
        </div>
      )}
    </div>
  );
}
