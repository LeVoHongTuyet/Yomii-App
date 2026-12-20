import { useFocusEffect } from 'expo-router';
import * as SecureStore from 'expo-secure-store';
import { useCallback, useState } from 'react';
import { useAuth } from './useAuth';

export function useHistoryKey() {
  const { user, ready } = useAuth();
  if (!ready) return null;
  const account = user
    ? String(user.id ?? user.username)
        .split('')
        .map((c) => c.charCodeAt(0))
        .join('-')
    : 'guest';
  return 'yomii.history.' + account;
}

async function read(key) {
  return JSON.parse((await SecureStore.getItemAsync(key)) || '[]');
}

let pending = Promise.resolve();
export function rememberChapter(key, { storyId, id, number, type }, reached = 0) {
  pending = pending
    .catch(() => {})
    .then(async () => {
      const previous = await read(key);
      const saved = previous.find((row) => row.id === id);
      const percent = Math.max(saved?.percent ?? 0, reached);
      const entries = [
        { storyId, id, number, type, percent },
        ...previous.filter((row) => row.storyId !== storyId),
      ];
      await SecureStore.setItemAsync(key, JSON.stringify(entries.slice(0, 20)));
    });
  return pending;
}

export function useHistory() {
  const key = useHistoryKey();
  const [history, setHistory] = useState([]);
  useFocusEffect(
    useCallback(() => {
      let active = true;
      setHistory([]);
      if (key)
        pending
          .catch(() => {})
          .then(() => read(key))
          .then((rows) => {
            if (active) setHistory(rows);
          })
          .catch(console.warn);
      return () => {
        active = false;
      };
    }, [key]),
  );
  // Chỉ ẩn trong lần xem này để giữ tiến độ nếu truyện được đăng lại.
  const hideUnavailable = useCallback((storyId) => {
    setHistory((rows) => rows.filter((row) => row.storyId !== storyId));
  }, []);
  return { history, hideUnavailable };
}
