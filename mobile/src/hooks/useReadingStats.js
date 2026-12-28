import { useFocusEffect } from 'expo-router';
import * as SecureStore from '../services/storage';
import { useCallback, useState } from 'react';
import { AppState } from 'react-native';
import { addDays, addReading, currentStreak, dayKey } from '../services/readingStats';
import { useHistoryKey } from './useHistory';

// Thời gian đọc lưu trên máy, theo từng tài khoản: { total: giây, days: { 'YYYY-MM-DD': giây }, streak }
const statsKey = (historyKey) => historyKey && historyKey.replace('yomii.history.', 'yomii.stats.');
const MAX_CHUNK = 120; // giây, tránh cộng dồn khi máy treo hay đồng hồ nhảy

// Mốc phút đọc để lên cấp; người mới bắt đầu ở Lv.1
export const LEVELS = [
  [0, 'Tân binh'],
  [30, 'Người đọc mới'],
  [120, 'Bạn của sách'],
  [300, 'Ham đọc'],
  [600, 'Mọt sách'],
  [1200, 'Thư sinh'],
  [2400, 'Học giả'],
  [4200, 'Hiền triết'],
  [6600, 'Đại học sĩ'],
  [10000, 'Huyền thoại'],
];

async function read(key) {
  try {
    const stats = JSON.parse((await SecureStore.getItemAsync(key)) || '{}');
    return { total: stats.total || 0, days: stats.days || {}, streak: stats.streak };
  } catch {
    return { total: 0, days: {} };
  }
}

let pending = Promise.resolve();
function addSeconds(key, seconds) {
  if (!key || seconds < 1) return pending;
  pending = pending
    .catch(() => {})
    .then(async () => {
      await SecureStore.setItemAsync(key, JSON.stringify(addReading(await read(key), seconds, new Date())));
    });
  return pending;
}

// Đếm thời gian khi màn đọc đang mở và app đang ở trên màn hình.
// reading = false khi chương đang tải hoặc bị lỗi, lúc đó không tính giờ.
export function useReadingTimer(reading) {
  const key = statsKey(useHistoryKey());
  useFocusEffect(
    useCallback(() => {
      if (!key || !reading) return;
      let start = AppState.currentState === 'active' ? Date.now() : null;
      const flush = () => {
        if (start == null) return;
        const now = Date.now();
        const seconds = Math.min(Math.round((now - start) / 1000), MAX_CHUNK);
        start = now;
        addSeconds(key, seconds).catch(console.warn);
      };
      const timer = setInterval(flush, 60000);
      const subscription = AppState.addEventListener('change', (state) => {
        if (state === 'active') {
          start = Date.now();
        } else {
          flush();
          start = null;
        }
      });
      return () => {
        clearInterval(timer);
        subscription.remove();
        flush();
      };
    }, [key, reading]),
  );
}

export function levelOf(totalSeconds) {
  const minutes = totalSeconds / 60;
  let index = 0;
  while (index + 1 < LEVELS.length && minutes >= LEVELS[index + 1][0]) index++;
  const next = LEVELS[index + 1]?.[0];
  return {
    level: index + 1,
    title: LEVELS[index][1],
    // Tiến độ tới cấp sau, 1 khi đã cấp cao nhất
    progress: next ? (minutes - LEVELS[index][0]) / (next - LEVELS[index][0]) : 1,
    minutesToNext: next ? Math.ceil(next - minutes) : 0,
  };
}

export function formatDuration(seconds) {
  const minutes = Math.floor(seconds / 60);
  const hours = Math.floor(minutes / 60);
  if (!hours) return `${minutes} phút`;
  return minutes % 60 ? `${hours} giờ ${minutes % 60} phút` : `${hours} giờ`;
}

function summarize(stats) {
  const { total, days } = stats;
  const today = new Date();
  const monday = addDays(today, -((today.getDay() + 6) % 7));
  const week = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'].map((label, i) => {
    const date = addDays(monday, i);
    return { label, seconds: days[dayKey(date)] || 0, today: dayKey(date) === dayKey(today) };
  });
  return {
    week,
    weekSeconds: week.reduce((sum, d) => sum + d.seconds, 0),
    streak: currentStreak(stats, today),
    ...levelOf(total),
  };
}

export function useReadingStats() {
  const key = statsKey(useHistoryKey());
  const [stats, setStats] = useState(() => summarize({ total: 0, days: {} }));
  useFocusEffect(
    useCallback(() => {
      let active = true;
      if (key)
        pending
          .catch(() => {})
          .then(() => read(key))
          .then((saved) => {
            if (active) setStats(summarize(saved));
          })
          .catch(console.warn);
      return () => {
        active = false;
      };
    }, [key]),
  );
  return stats;
}
