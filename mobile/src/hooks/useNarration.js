import AsyncStorage from '@react-native-async-storage/async-storage';
import { setAudioModeAsync, setIsAudioActiveAsync } from 'expo-audio';
import { useFocusEffect } from 'expo-router';
import * as Speech from 'expo-speech';
import { useCallback, useEffect, useState, useSyncExternalStore } from 'react';
import { Alert, AppState, Platform } from 'react-native';
import { applyServerBookmarks, bookmarkChanges, bookmarkList, markedChapters, readerPrefix, storyPrefix } from '../services/bookmarks';
import { syncBookmarks as pushBookmarks } from '../data/api';
import { createNarrator } from '../services/narration';
import { readPrefs } from '../services/readerPrefs';

// Android's native SpeechOptions accepts scalar fields only. Keep the event
// callbacks available to expo-speech in JS without sending them across the bridge.
const driver = {
  stop: Speech.stop,
  async prepare() {
    if (Platform.OS !== 'ios') return;
    await setAudioModeAsync({
      playsInSilentMode: true,
      allowsRecording: false,
      interruptionMode: 'mixWithOthers',
    });
    await setIsAudioActiveAsync(true);
  },
  speak(text, { language, voice, rate, ...callbacks }) {
    if (Platform.OS === 'ios') {
      return Speech.speak(text, {
        language, voice, rate, volume: 1, useApplicationAudioSession: true, ...callbacks,
      });
    }
    if (Platform.OS !== 'android') return Speech.speak(text, { language, voice, rate, ...callbacks });
    const options = { language: language.split(/[-_]/)[0], voice, rate, pitch: 1, volume: 1 };
    for (const [name, value] of Object.entries(callbacks)) Object.defineProperty(options, name, { value });
    Speech.speak(text, options);
  },
};

export function readerKeys(userId, chapter) {
  return [readerPrefix(userId) + '.preferences', storyPrefix(userId, chapter.storyId) + chapter.id];
}

// Các chương đã đánh dấu của một truyện, lấy từ dữ liệu đọc lưu trên máy.
// Mọi dấu trang của người đọc, mới nhất trước (GM5)
export async function loadBookmarks(userId) {
  const prefix = readerPrefix(userId) + '.';
  const keys = (await AsyncStorage.getAllKeys()).filter(key => key.startsWith(prefix) && !key.endsWith('.preferences'));
  return bookmarkList(await AsyncStorage.multiGet(keys));
}

// Bỏ dấu trang nhưng giữ vị trí đọc của chương
export async function removeBookmark(key) {
  const data = JSON.parse((await AsyncStorage.getItem(key)) || '{}');
  await AsyncStorage.setItem(key, JSON.stringify({ ...data, marked: false, note: '', markY: null, markedAt: null, changedAt: Date.now() }));
}

// GM17: gửi dấu trang trên máy lên server và nhận bản mới hơn từ máy khác.
// authed là hàm gọi API kèm đăng nhập từ useAuth. Lỗi mạng thì bỏ qua, lần sau đồng bộ lại.
let syncing = null;
export function syncBookmarks(userId, authed) {
  if (!authed || userId == null || userId === 'guest') return Promise.resolve();
  syncing ??= (async () => {
    const prefix = readerPrefix(userId) + '.';
    const keys = (await AsyncStorage.getAllKeys()).filter(key => key.startsWith(prefix) && !key.endsWith('.preferences'));
    const entries = await AsyncStorage.multiGet(keys);
    const items = await authed(pushBookmarks, bookmarkChanges(entries));
    const writes = applyServerBookmarks(storyId => storyPrefix(userId, storyId), entries, items);
    if (writes.length) await AsyncStorage.multiSet(writes);
  })().catch(() => {}).finally(() => { syncing = null; });
  return syncing;
}

export async function loadMarked(userId, storyId) {
  const prefix = storyPrefix(userId, storyId);
  const keys = (await AsyncStorage.getAllKeys()).filter(key => key.startsWith(prefix));
  return markedChapters(await AsyncStorage.multiGet(keys));
}

export async function loadReader(userId, chapter, jumpToMark = false) {
  const keys = readerKeys(userId, chapter);
  const values = await AsyncStorage.multiGet(keys);
  const [stored, saved] = values.map(([, value]) => JSON.parse(value || '{}'));
  const prefs = readPrefs(stored);
  // Mở từ danh sách Dấu trang thì cuộn tới chỗ đã đánh dấu thay vì chỗ đọc dở
  const y = jumpToMark && saved.marked && saved.markY != null ? saved.markY : saved.y;
  return { ...saved, y, ...prefs, prefs, userId, storyId: chapter.storyId, chapterId: chapter.id, keys };
}

function makeSession(rows, initial) {
  const listeners = new Set();
  const sentences = new Map();
  let lastIndex;
  const player = createNarrator(driver, rows, initial, state => {
    if (lastIndex !== state.index) sentences.get(lastIndex)?.();
    lastIndex = state.index;
    sentences.get(state.index)?.();
    listeners.forEach(fn => fn());
  });
  let previous = '';
  const session = {
    player,
    subscribeSentence(index, fn) {
      sentences.set(index, fn);
      return () => sentences.delete(index);
    },
    subscribe(fn) {
      listeners.add(fn);
      return () => listeners.delete(fn);
    },
    y: initial.y || 0,
    marked: initial.marked || false,
    // Dấu trang (GM5): vị trí cuộn lúc đánh dấu, ghi chú, và tên để hiện trong danh sách Dấu trang
    note: initial.note || '',
    markY: initial.markY ?? null,
    markedAt: initial.markedAt ?? null,
    changedAt: initial.changedAt ?? null,
    label: initial.label || null,
    size: initial.size,
    spacing: initial.spacing,
    theme: initial.theme,
    scroll(y) { session.y = Math.max(0, y); },
    customize(changes) {
      Object.assign(session, changes);
      session.save();
    },
    save() {
      const { index, offset, rate, voice, ended } = player.current();
      const { userId, storyId, chapterId, keys } = initial;
      // Giữ các cài đặt khác (vd. chế độ truyện tranh) đã lưu cùng khóa.
      const prefs = JSON.stringify({ ...initial.prefs, rate, voice,
        size: session.size, spacing: session.spacing, theme: session.theme });
      const data = JSON.stringify({ userId, storyId, chapterId, index, offset, ended,
        position: (rows[index]?.start || 0) + offset, y: session.y, marked: session.marked,
        note: session.note, markY: session.markY, markedAt: session.markedAt, changedAt: session.changedAt, label: session.label });
      if (previous === prefs + data) return;
      previous = prefs + data;
      AsyncStorage.multiSet([[keys[0], prefs], [keys[1], data]]).catch(e => {
        previous = '';
        console.warn(e);
      });
    },
  };
  return session;
}

export function useNarration(rows, initial) {
  const [session] = useState(() => makeSession(rows, initial));
  const { player } = session;
  const state = useSyncExternalStore(session.subscribe, player.current);
  const [voices, setVoices] = useState(null);
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    let live = true;
    Speech.getAvailableVoicesAsync().then(list => {
      if (!live) return;
      const available = list.filter(v => v.identifier && v.language)
        .sort((a, b) => Number(isVietnamese(b)) - Number(isVietnamese(a)));
      const selected = available.find(v => v.identifier === initial.voice?.identifier)
        || available.find(v => isVietnamese(v) && !v.identifier.includes('network'))
        || available.find(isVietnamese);
      if (selected || initial.voice) player.configure({ voice: selected });
      setVoices(available);
    }).catch(() => { if (live) setVoices([]); });
    return () => { live = false; };
  }, [initial, player, retry]);

  useFocusEffect(useCallback(() => {
    const interval = setInterval(session.save, 3000);
    const listener = AppState.addEventListener('change', status => {
      if (status !== 'active') {
        player.pause();
        session.save();
      }
    });
    return () => {
      clearInterval(interval);
      listener.remove();
      player.close();
      session.save();
    };
  }, [session, player]));

  useEffect(() => {
    if (!state.playing) session.save();
  }, [session, state]);
  useEffect(() => {
    if (state.error) Alert.alert('Nghe truyện', state.error);
  }, [state.error]);

  const canListen = useCallback(selectVoice => {
    if (!voices) {
      Alert.alert('Đang tải giọng đọc', 'Vui lòng thử lại sau giây lát.');
      return false;
    }
    if (state.voice && voices.some(v => v.identifier === state.voice.identifier)) return true;
    Alert.alert('Chưa có giọng tiếng Việt', 'Hãy cài giọng tiếng Việt trong cài đặt chuyển văn bản thành giọng nói của máy, rồi tải lại.', [
      { text: 'Đóng', style: 'cancel' },
      ...(voices.length ? [{ text: 'Giọng khác', onPress: selectVoice }] : []),
      { text: 'Tải lại', onPress: () => setRetry(n => n + 1) },
    ]);
    return false;
  }, [voices, state.voice]);
  return { session, player, state, voices, canListen };
}

function isVietnamese(voice) {
  return /^vi([-_]|$)/i.test(voice.language);
}
