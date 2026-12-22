import AsyncStorage from '@react-native-async-storage/async-storage';
import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { addRead } from '../services/readChapters';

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

// Tập id chương đã đọc xong; tải lại mỗi khi quay về màn hình.
export function useReadChapters(historyKey, storyId) {
  const [read, setRead] = useState(() => new Set());
  useFocusEffect(useCallback(() => {
    if (!historyKey) return undefined;
    let live = true;
    pending.catch(() => {}).then(() => load(historyKey, storyId)).then(ids => {
      if (live) setRead(new Set(ids));
    });
    return () => { live = false; };
  }, [historyKey, storyId]));
  return read;
}
