import { useCallback, useState } from 'react';
import { fetchExactFare, fetchFares } from '../api/explore';
import type { TrainDetails } from '../api/trains';
import { useLoaded } from '../explore/useLoaded';
import { rupees } from '../tracking/money';

type Exact = { rupees: number; date: string } | 'loading' | 'unavailable';
const dayFormat = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', timeZone: 'UTC' });

/** What a ticket roughly costs. For real trains, the exact price can be looked up class by class. */
export function Fares({ train, initialFrom, initialTo }: { train: TrainDetails; initialFrom?: string; initialTo?: string }) {
  const { stops, number, simulated } = train;
  const [from, setFrom] = useState(initialFrom ?? stops[0]!.code);
  const [to, setTo] = useState(initialTo ?? stops[stops.length - 1]!.code);
  const [exact, setExact] = useState<Record<string, Exact>>({});
  const load = useCallback((signal: AbortSignal) => fetchFares(number, from, to, signal), [number, from, to]);
  const { data: fares, failed } = useLoaded(load);
  const fromIndex = stops.findIndex((stop) => stop.code === from);
  const toIndex = stops.findIndex((stop) => stop.code === to);
  const estimated = fares?.some((fare) => fare.rupees !== null);

  function chooseFrom(code: string) {
    setFrom(code);
    setExact({});
    if (stops.findIndex((stop) => stop.code === code) >= toIndex) setTo(stops[stops.length - 1]!.code);
  }

  async function check(code: string) {
    const key = `${from}-${to}-${code}`;
    setExact((before) => ({ ...before, [key]: 'loading' }));
    const answer: Exact = await fetchExactFare(number, code, from, to).catch(() => 'unavailable' as const);
    setExact((before) => ({ ...before, [key]: answer }));
  }

  return (
    <section className="fares">
      <h2 className="section-title">Ticket prices</h2>
      <div className="fare-stretch">
        <label>From
          <select value={from} onChange={(event) => chooseFrom(event.target.value)}>
            {stops.slice(0, -1).map((stop) => <option key={stop.code} value={stop.code}>{stop.name}</option>)}
          </select>
        </label>
        <label>To
          <select value={to} onChange={(event) => { setTo(event.target.value); setExact({}); }}>
            {stops.slice(fromIndex + 1).map((stop) => <option key={stop.code} value={stop.code}>{stop.name}</option>)}
          </select>
        </label>
      </div>
      {failed && <p className="muted" role="status">Can't load prices right now.</p>}
      {fares?.length === 0 && <p className="muted">Prices aren't available for this kind of train.</p>}
      <ul>
        {fares?.map((fare) => {
          const answer = exact[`${from}-${to}-${fare.code}`];
          return (
            <li key={fare.code}>
              <span>{fare.label}<small>{fare.code}</small></span>
              <span className="price">
                {typeof answer === 'object' ? (
                  <><b>{rupees(answer.rupees)}</b><small>for {dayFormat.format(new Date(answer.date))}</small></>
                ) : (
                  <>
                    {fare.rupees !== null ? <b>about {rupees(fare.rupees)}</b> : <small>No typical price</small>}
                    {!simulated && (answer === 'unavailable'
                      ? <small>Not sold on this train, or not known</small>
                      : <button onClick={() => check(fare.code)} disabled={answer === 'loading'}>{answer === 'loading' ? 'Checking…' : 'Check price'}</button>)}
                  </>
                )}
              </span>
            </li>
          );
        })}
      </ul>
      {fares && fares.length > 0 && (
        <p className="muted">
          For one adult. {estimated && 'Prices marked “about” are worked out from the distance, and this train may not have every class. '}
          Book and confirm the price on IRCTC.
        </p>
      )}
    </section>
  );
}
