import { useCallback, useEffect, useState } from 'react';

// Gọi API khi mở màn hình. fetcher phải bọc trong useCallback.
// Khi tải lại (reload), data cũ được giữ tới lúc có data mới để màn hình không nhấp nháy.
export function useLoad(fetcher, { enabled = true } = {}) {
  const [result, setResult] = useState(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!enabled) return;
    let active = true;
    const finish = (state) => {
      if (!active) return;
      setResult((previous) => ({
        fetcher,
        attempt,
        state: { ...state, data: state.error && previous?.fetcher === fetcher ? previous.state.data : state.data },
      }));
    };
    fetcher()
      .then((data) => finish({ data, error: '', loading: false }))
      .catch((e) => finish({ data: null, error: e.message, status: e.status, loading: false }));
    return () => {
      active = false;
    };
  }, [fetcher, attempt, enabled]);

  const reload = useCallback(() => setAttempt((n) => n + 1), []);
  const current = result?.fetcher === fetcher ? result : null;
  const state = current?.attempt === attempt
    ? current.state
    : { data: current?.state.data ?? null, error: '', loading: true };
  return { ...state, reload };
}
