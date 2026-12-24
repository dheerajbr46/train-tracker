import { useCallback, useEffect, useState } from 'react';
import { fetchTrips, type Trips } from '../api/trips';

const UPDATE_MS = 10_000;

/** Saved trips, kept up to date while the page is visible. */
export function useTrips(): { saved: Trips | null; failed: boolean; reload: () => void } {
  const [saved, setSaved] = useState<Trips | null>(null);
  const [failed, setFailed] = useState(false);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    const abort = new AbortController();
    const load = () => {
      if (document.hidden) return;
      fetchTrips(abort.signal)
        .then((latest) => {
          setSaved(latest);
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
  }, [version]);

  return { saved, failed, reload: useCallback(() => setVersion((n) => n + 1), []) };
}
