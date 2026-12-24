import { useEffect, useState, type FormEvent } from 'react';
import { ApiError } from '../api/http';
import { addTrip, fetchDepartures, type Departure } from '../api/trips';
import type { TrainDetails } from '../api/trains';
import { clockTime } from '../tracking/format';
import { tripDate } from '../trips/tripText';

interface Props {
  train: TrainDetails;
  onSaved: () => void;
  onCancel: () => void;
}

export function AddTrip({ train, onSaved, onCancel }: Props) {
  const { stops } = train;
  const [boarding, setBoarding] = useState(0);
  const [destination, setDestination] = useState(stops.length - 1);
  const [departures, setDepartures] = useState<Departure[] | null>(null);
  const [runStart, setRunStart] = useState<number | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const boardingCode = stops[boarding]!.code;
  useEffect(() => {
    const abort = new AbortController();
    setDepartures(null);
    fetchDepartures(train.number, boardingCode, abort.signal)
      .then((found) => {
        setDepartures(found);
        // Keep the chosen day when only the station changes.
        setRunStart((chosen) => (found.some((run) => run.runStart === chosen) ? chosen : (found[0]?.runStart ?? null)));
      })
      .catch(() => {
        if (!abort.signal.aborted) setError("Can't load the dates right now. Try again in a moment.");
      });
    return () => abort.abort();
  }, [train.number, boardingCode]);

  function chooseBoarding(index: number) {
    setBoarding(index);
    if (destination <= index) setDestination(stops.length - 1);
  }

  async function save(event: FormEvent) {
    event.preventDefault();
    if (runStart === null) return;
    setSaving(true);
    setError(null);
    try {
      await addTrip({ trainNumber: train.number, runStart, boarding: boardingCode, destination: stops[destination]!.code });
      onSaved();
    } catch (e) {
      setError((e instanceof ApiError && e.userMessage) || "Couldn't save the trip. Try again in a moment.");
      setSaving(false);
    }
  }

  return (
    <form className="add-trip" onSubmit={save}>
      <h2>Add to my trips</h2>
      <label>
        Board at
        <select value={boarding} onChange={(event) => chooseBoarding(Number(event.target.value))}>
          {stops.slice(0, -1).map((stop, index) => (
            <option key={stop.code} value={index}>{stop.name}</option>
          ))}
        </select>
      </label>
      <label>
        Get off at
        <select value={destination} onChange={(event) => setDestination(Number(event.target.value))}>
          {stops.map((stop, index) => index > boarding && <option key={stop.code} value={index}>{stop.name}</option>)}
        </select>
      </label>
      <label>
        Departure
        <select value={runStart ?? ''} disabled={!departures?.length} onChange={(event) => setRunStart(Number(event.target.value))}>
          {!departures && <option value="">Loading…</option>}
          {departures?.length === 0 && <option value="">No departures in the next 60 days</option>}
          {departures?.map((run) => (
            <option key={run.runStart} value={run.runStart}>
              {tripDate(run.scheduledDeparture)}, {clockTime(run.scheduledDeparture)}
            </option>
          ))}
        </select>
      </label>
      {error && <p className="notice" role="alert">{error}</p>}
      <div className="actions">
        <button className="primary" disabled={saving || runStart === null}>{saving ? 'Saving…' : 'Save trip'}</button>
        <button type="button" onClick={onCancel}>Cancel</button>
      </div>
    </form>
  );
}
