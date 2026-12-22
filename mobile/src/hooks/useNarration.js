import AsyncStorage from '@react-native-async-storage/async-storage';
import { setAudioModeAsync, setIsAudioActiveAsync } from 'expo-audio';
import { useFocusEffect } from 'expo-router';
import * as Speech from 'expo-speech';
import { useCallback, useEffect, useState, useSyncExternalStore } from 'react';
import { Alert, AppState, Platform } from 'react-native';
import { markedChapters, readerPrefix, storyPrefix } from '../services/bookmarks';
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
export async function loadMarked(userId, storyId) {
  const prefix = storyPrefix(userId, storyId);
  const keys = (await AsyncStorage.getAllKeys()).filter(key => key.startsWith(prefix));
  return markedChapters(await AsyncStorage.multiGet(keys));
}

export async function loadReader(userId, chapter) {
  const keys = readerKeys(userId, chapter);
  const values = await AsyncStorage.multiGet(keys);
  const [stored, saved] = values.map(([, value]) => JSON.parse(value || '{}'));
  const prefs = readPrefs(stored);
  return { ...saved, ...prefs, prefs, userId, storyId: chapter.storyId, chapterId: chapter.id, keys };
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
        position: (rows[index]?.start || 0) + offset, y: session.y, marked: session.marked });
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
