import { useState } from 'react';
import { ApiError } from '../api/http';
import { fetchUsualDelays, type UsualDelays } from '../api/trains';
import { duration } from '../tracking/format';

const MINUTE = 60_000;

/** How late a train has been on average. Only looked up when asked, because it can cost a request. */
export function UsualDelay({ number, simulated }: { number: string; simulated: boolean }) {
  const [answer, setAnswer] = useState<UsualDelays | 'loading' | 'none' | 'failed' | null>(null);

  async function ask() {
    setAnswer('loading');
    setAnswer(await fetchUsualDelays(number).catch((e) => (e instanceof ApiError && e.status === 404 ? 'none' : 'failed')));
  }

  if (answer === null || answer === 'loading') {
    return <button className="add-trip-button" disabled={answer !== null} onClick={ask}>{answer ? 'Looking…' : 'Is it usually late?'}</button>;
  }
  if (typeof answer === 'string') {
    return <p className="muted" role="status">{answer === 'none' ? "There's no history for this train yet." : "Can't look that up right now."}</p>;
  }
  return (
    <section className="usual">
      <h2 className="section-title">How late it usually is</h2>
      {answer.punctualPercent !== null && <p>On time about {Math.round(answer.punctualPercent)}% of the time.</p>}
      <ul>
        {answer.stations.map((stop) => (
          <li key={stop.code}>
            <span>{stop.name}</span>
            <span>{stop.minutes < 5 ? 'About on time' : `${duration(stop.minutes * MINUTE)} late`}</span>
          </li>
        ))}
      </ul>
      <p className="muted">{simulated ? 'Made up, like the train itself.' : "Average of past runs, from RailRadar. Today can be different."}</p>
    </section>
  );
}
