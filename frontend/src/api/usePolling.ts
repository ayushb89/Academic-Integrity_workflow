import { useCallback, useEffect, useRef, useState } from "react";

/** Loads data now and every `ms` milliseconds; exposes loading/error so screens never show stale fake data. */
export function usePolling<T>(load: () => Promise<T>, ms: number, deps: unknown[] = []) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const loader = useRef(load);
  loader.current = load;
  const refresh = useCallback(async () => {
    try { setData(await loader.current()); setError(null); }
    catch (e) { setError((e as Error).message); }
    finally { setLoading(false); }
  }, []);
  useEffect(() => {
    setLoading(true);
    refresh();
    const h = setInterval(refresh, ms);
    return () => clearInterval(h);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  return { data, error, loading, refresh };
}
