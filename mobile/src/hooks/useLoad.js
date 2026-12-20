import { useCallback, useEffect, useState } from 'react';

// Gọi API khi mở màn hình. fetcher phải bọc trong useCallback.
export function useLoad(fetcher) {
  const [result, setResult] = useState(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let active = true;
    const finish = (state) => {
      if (active) setResult({ fetcher, attempt, state });
    };
    fetcher()
      .then((data) => finish({ data, error: '', loading: false }))
      .catch((e) => finish({ data: null, error: e.message, status: e.status, loading: false }));
    return () => {
      active = false;
    };
  }, [fetcher, attempt]);

  const reload = useCallback(() => setAttempt((n) => n + 1), []);
  const state = result?.fetcher === fetcher && result.attempt === attempt
    ? result.state
    : { data: null, error: '', loading: true };
  return { ...state, reload };
}
