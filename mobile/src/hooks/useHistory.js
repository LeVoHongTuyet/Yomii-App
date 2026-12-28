import { addVisit } from '../services/library';
import { libraryChanges, mergeLibraryVisits, mergeReadingHistory, sameHistory } from '../services/librarySync';
import { useFocusEffect } from 'expo-router';
import * as SecureStore from '../services/storage';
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
const accountRequests = new Map();

function queueStorage(action) {
  pending = pending.catch(() => {}).then(action);
  return pending;
}

function queueAccountRequest(key, action) {
  const queued = (accountRequests.get(key) ?? Promise.resolve()).catch(() => {}).then(action);
  accountRequests.set(key, queued);
  return queued.finally(() => {
    if (accountRequests.get(key) === queued) accountRequests.delete(key);
  });
}

async function readCutoff(key) {
  return Number(await SecureStore.getItemAsync(key + '.views-cleared')) || 0;
}

function cacheLibrary(key, server) {
  return queueStorage(async () => {
    const cutoff = Math.max(await readCutoff(key), server.visitsClearedAt ?? 0);
    const history = mergeReadingHistory(await read(key), server.history);
    const visits = mergeLibraryVisits(await read(key + '.views'), server.visits, cutoff);
    await SecureStore.setItemAsync(key, JSON.stringify(history));
    await SecureStore.setItemAsync(key + '.views', JSON.stringify(visits));
    if (cutoff) await SecureStore.setItemAsync(key + '.views-cleared', String(cutoff));
    return { history, visits };
  });
}

export function syncLibrary(key, exchange) {
  return queueAccountRequest(key, async () => {
    const [history, visits] = await Promise.all([loadHistory(key), loadHistory(key + '.views')]);
    const server = await exchange();
    if (!server) return { history, visits };
    const changes = libraryChanges(history, visits, server);
    const merged = changes.history.length || changes.visits.length ? await exchange(changes) : server;
    return cacheLibrary(key, merged);
  });
}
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

export function clearVisits(key, clearServer) {
  return queueAccountRequest(key, async () => {
    const server = await clearServer();
    if (server) return cacheLibrary(key, server);
    return queueStorage(() => SecureStore.deleteItemAsync(key + '.views'));
  });
}

export function rememberChapter(key, { storyId, id, number, type }, reached = 0, readAt = Date.now()) {
  pending = pending
    .catch(() => {})
    .then(async () => {
      const previous = await read(key);
      const entries = mergeReadingHistory([{ storyId, id, number, type, percent: reached, readAt }], previous);
      await SecureStore.setItemAsync(key, JSON.stringify(entries));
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
  const { exchangeLibrary } = useAuth();
  const [result, setResult] = useState(null);
  useFocusEffect(
    useCallback(() => {
      let active = true;
      if (key) {
        // Lịch sử không đổi thì giữ mảng cũ, tránh gọi lại API mỗi lần mở tab
        const apply = (rows) => {
          if (active) setResult((current) => (
            current?.key === key && sameHistory(current.rows, rows) ? current : { key, rows }
          ));
        };
        loadHistory(key).then(apply).catch(console.warn);
        syncLibrary(key, exchangeLibrary).then(({ history }) => apply(history)).catch(() => {
          // Khi mất mạng, tiếp tục dùng bản lưu trên máy.
        });
      }
      return () => {
        active = false;
      };
    }, [key, exchangeLibrary]),
  );
  // Chỉ ẩn trong lần xem này để giữ tiến độ nếu truyện được đăng lại.
  const hideUnavailable = useCallback((storyId) => {
    setResult((current) => current && {
      ...current, rows: current.rows.filter((row) => row.storyId !== storyId),
    });
  }, []);
  return { history: result?.key === key ? result.rows : EMPTY_HISTORY, hideUnavailable };
}

const EMPTY_HISTORY = [];
