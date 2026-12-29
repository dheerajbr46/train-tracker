import { useEffect, useState } from 'react';
import { fetchMapTrains, type Area, type MapView } from '../api/trains';
import type { TrainType } from '../icons/trainTypes';

/** In real life trains barely move on the screen in 20 seconds. Sped-up demo trains do. */
export const mapUpdateMs = (view: MapView | null) => (view?.clockRate === 1 ? 20_000 : 5_000);

/**
 * Trains in the visible area, kept up to date while the page is visible.
 *
 * @param area null to stop
 * @param types only these kinds, or all if empty. Must be the same array until the choice changes.
 */
export function useMapTrains(area: Area | null, types: TrainType[]): { view: MapView | null; failed: boolean } {
  const [view, setView] = useState<MapView | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    if (!area) return;
    const abort = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    const load = () => {
      clearTimeout(timer);
      if (document.hidden) return;
      let next = mapUpdateMs(null);
      fetchMapTrains(area, types, abort.signal)
        .then((latest) => {
          setView(latest);
          setFailed(false);
          next = mapUpdateMs(latest);
        })
        .catch(() => {
          if (!abort.signal.aborted) setFailed(true);
        })
        .finally(() => {
          if (!abort.signal.aborted) timer = setTimeout(load, next);
        });
    };
    load();
    document.addEventListener('visibilitychange', load);
    return () => {
      clearTimeout(timer);
      document.removeEventListener('visibilitychange', load);
      abort.abort();
    };
  }, [area, types]);

  return { view, failed };
}
