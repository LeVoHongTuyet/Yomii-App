import { useCallback, useEffect, useState } from 'react';

// Gọi API khi mở màn hình. fetcher phải bọc trong useCallback.
export function useLoad(fetcher) {
  const [state, setState] = useState({ data: null, error: '', loading: true });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let active = true;
    setState({ data: null, error: '', loading: true });
    fetcher()
      .then((data) => active && setState({ data, error: '', loading: false }))
      .catch((e) => active && setState({ data: null, error: e.message, loading: false }));
    return () => {
      active = false;
    };
  }, [fetcher, attempt]);

  const reload = useCallback(() => setAttempt((n) => n + 1), []);
  return { ...state, reload };
}
