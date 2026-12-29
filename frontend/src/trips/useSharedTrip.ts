import { useEffect, useState } from 'react';
import { fetchSharedTrip, type Trips } from '../api/trips';

const UPDATE_MS = 15_000;

/** A trip somebody shared, kept up to date while the page is visible. */
export function useSharedTrip(token: string | null): { trips: Trips | null; failed: boolean } {
  const [trips, setTrips] = useState<Trips | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setTrips(null);
    setFailed(false);
    if (!token) return;
    const abort = new AbortController();
    const load = () => {
      if (document.hidden) return;
      fetchSharedTrip(token, abort.signal)
        .then((latest) => {
          setTrips(latest);
          setFailed(false);
        })
        .catch(() => {
          if (!abort.signal.aborted) setFailed(true);
        });
    };
    load();
    const timer = setInterval(load, UPDATE_MS);
    document.addEventListener('visibilitychange', load);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', load);
      abort.abort();
    };
  }, [token]);

  return { trips, failed };
}
