import AsyncStorage from '@react-native-async-storage/async-storage';
import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { readerPrefix } from '../services/bookmarks';
import { readPrefs } from '../services/readerPrefs';

export const prefsKey = (userId) => readerPrefix(userId) + '.preferences';

async function loadRaw(userId) {
  try {
    return JSON.parse((await AsyncStorage.getItem(prefsKey(userId))) || '{}');
  } catch {
    return {};
  }
}

export async function loadPrefs(userId) {
  return readPrefs(await loadRaw(userId));
}

// Gộp vào cài đặt đã lưu để không xóa mất giọng đọc, tốc độ đọc.
export async function savePrefs(userId, changes) {
  const next = { ...(await loadRaw(userId)), ...changes };
  await AsyncStorage.setItem(prefsKey(userId), JSON.stringify(next));
  return readPrefs(next);
}

// Đọc lại mỗi khi màn hình hiện, để thay đổi ở màn khác được áp dụng.
export function useReaderPrefs(userId) {
  const [prefs, setPrefs] = useState(null);
  useFocusEffect(useCallback(() => {
    let live = true;
    loadPrefs(userId).then(value => { if (live) setPrefs(value); });
    return () => { live = false; };
  }, [userId]));
  const update = useCallback((changes) => {
    setPrefs(previous => readPrefs({ ...previous, ...changes }));
    savePrefs(userId, changes).catch(console.warn);
  }, [userId]);
  return [prefs, update];
}
