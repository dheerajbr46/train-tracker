import { useEffect, useState } from 'react';
import { fetchTrain, watchTrain, type PositionUpdate, type TrainDetails } from '../api/trains';

export interface TrackedTrain {
  details: TrainDetails | null;
  update: PositionUpdate | null;
  connected: boolean;
  failed: boolean;
  retry: () => void;
}

const EMPTY = { details: null, update: null, connected: true, failed: false };

export function useTrain(number: string | null): TrackedTrain {
  const [state, setState] = useState<Omit<TrackedTrain, 'retry'>>(EMPTY);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    setState(EMPTY);
    if (!number) return;
    const abort = new AbortController();
    let stopWatching = () => {};

    fetchTrain(number, abort.signal)
      .then((details) => {
        if (abort.signal.aborted) return;
        setState((current) => ({ ...current, details }));
        stopWatching = watchTrain(
          number,
          (update) => setState((current) => ({ ...current, update, connected: true })),
          (connected) => setState((current) => ({ ...current, connected })),
        );
      })
      .catch(() => {
        if (!abort.signal.aborted) setState((current) => ({ ...current, failed: true }));
      });

    return () => {
      abort.abort();
      stopWatching();
    };
  }, [number, attempt]);

  return { ...state, retry: () => setAttempt((n) => n + 1) };
}
