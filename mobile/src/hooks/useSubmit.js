import { useState } from 'react';

// Dùng cho các form: chặn bấm 2 lần và giữ thông báo lỗi
export function useSubmit() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function submit(action) {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      await action();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return { busy, error, submit };
}
