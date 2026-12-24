import { useEffect, useState } from 'react';
import { fetchMapTrains, type Area, type MapView } from '../api/trains';

export const MAP_UPDATE_MS = 5_000;

/** Trains in the visible area, kept up to date while the page is visible. Pass null to stop. */
export function useMapTrains(area: Area | null): { view: MapView | null; failed: boolean } {
  const [view, setView] = useState<MapView | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    if (!area) return;
    const abort = new AbortController();
    const load = () => {
      if (document.hidden) return;
      fetchMapTrains(area, abort.signal)
        .then((latest) => {
          setView(latest);
          setFailed(false);
        })
        .catch(() => {
          if (!abort.signal.aborted) setFailed(true);
        });
    };
    load();
    const timer = setInterval(load, MAP_UPDATE_MS);
    document.addEventListener('visibilitychange', load);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', load);
      abort.abort();
    };
  }, [area]);

  return { view, failed };
}
