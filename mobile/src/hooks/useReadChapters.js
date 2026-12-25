import AsyncStorage from '@react-native-async-storage/async-storage';
import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { addRead } from '../services/readChapters';
import { syncReadMarks } from '../data/api';
import { useAuth } from './useAuth';

// historyKey đã tách theo tài khoản (xem useHistoryKey).
const storageKey = (historyKey, storyId) => historyKey + '.read.' + storyId;

async function load(historyKey, storyId) {
  try {
    const ids = JSON.parse((await AsyncStorage.getItem(storageKey(historyKey, storyId))) || '[]');
    return Array.isArray(ids) ? ids.map(String) : [];
  } catch {
    return [];
  }
}

let pending = Promise.resolve();

export function markChapterRead(historyKey, storyId, chapterId) {
  pending = pending.catch(() => {}).then(async () => {
    const ids = await load(historyKey, storyId);
    const next = addRead(ids, chapterId);
    if (next !== ids) await AsyncStorage.setItem(storageKey(historyKey, storyId), JSON.stringify(next));
  });
  return pending;
}

// GM17: gửi các chương đã đọc trên máy lên server, nhận lại hợp của mọi máy rồi lưu lại.
export function syncReadChapters(historyKey, storyId, authed) {
  pending = pending.catch(() => {}).then(async () => {
    const ids = await load(historyKey, storyId);
    const numeric = ids.map(Number).filter(Number.isFinite);
    const result = await authed(syncReadMarks, Number(storyId), numeric);
    const merged = await load(historyKey, storyId);
    const all = (result?.chapterIds || []).map(String).reduce((list, id) => addRead(list, id), merged);
    if (all !== merged) await AsyncStorage.setItem(storageKey(historyKey, storyId), JSON.stringify(all));
  }).catch(() => {
    // Lỗi mạng: dữ liệu vẫn trên máy, lần sau đồng bộ lại.
  });
  return pending;
}

// Tập id chương đã đọc xong; tải lại mỗi khi quay về màn hình.
export function useReadChapters(historyKey, storyId) {
  const [read, setRead] = useState(() => new Set());
  const { user, authed } = useAuth();
  useFocusEffect(useCallback(() => {
    if (!historyKey) return undefined;
    let live = true;
    const show = () => pending.catch(() => {}).then(() => load(historyKey, storyId)).then(ids => {
      if (live) setRead(new Set(ids));
    });
    show();
    if (user && storyId != null) syncReadChapters(historyKey, storyId, authed).then(show);
    return () => { live = false; };
  }, [historyKey, storyId, user, authed]));
  return read;
}
