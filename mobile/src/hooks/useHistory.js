import { addVisit } from '../services/library';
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
export async function loadHistory(key) {
  await pending.catch(() => {});
  return read(key);
}

export function rememberVisit(key, storyId, genre) {
  const now = Date.now();
  pending = pending.catch(() => {}).then(async () => {
    if ((await read(key)).some(row => row.storyId === storyId)) return;
    const visits = addVisit(await read(key + '.views'), storyId, genre, now);
    await SecureStore.setItemAsync(key + '.views', JSON.stringify(visits));
  });
  return pending;
}

export function clearVisits(key) {
  pending = pending.catch(() => {}).then(() => SecureStore.deleteItemAsync(key + '.views'));
  return pending;
}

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
      if (!previous.some(row => row.storyId === storyId)) {
        const views = await read(key + '.views');
        const remaining = views.filter(row => row.storyId !== storyId);
        if (remaining.length !== views.length) {
          await SecureStore.setItemAsync(key + '.views', JSON.stringify(remaining));
        }
      }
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
        loadHistory(key)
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
