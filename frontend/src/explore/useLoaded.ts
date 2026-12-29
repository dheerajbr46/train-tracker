import { useEffect, useState } from 'react';

export interface Loaded<T> {
  data: T | null;
  failed: boolean;
}

/**
 * Loads something once, or again and again, and forgets the answer to an old question.
 *
 * @param load must stay the same function until the question changes
 */
export function useLoaded<T>(load: (signal: AbortSignal) => Promise<T>, everyMs?: number): Loaded<T> {
  const [state, setState] = useState<Loaded<T>>({ data: null, failed: false });

  useEffect(() => {
    const abort = new AbortController();
    const run = () => {
      if (document.hidden && everyMs) return;
      load(abort.signal)
        .then((data) => setState({ data, failed: false }))
        .catch(() => {
          if (!abort.signal.aborted) setState((before) => ({ ...before, failed: true }));
        });
    };
    run();
    const timer = everyMs ? setInterval(run, everyMs) : undefined;
    return () => {
      clearInterval(timer);
      abort.abort();
    };
  }, [load, everyMs]);

  return state;
}
