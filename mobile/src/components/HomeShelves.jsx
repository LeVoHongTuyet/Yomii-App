import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import { useEffect, useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, View } from 'react-native';
import Text from './ThemedText';
import { storyTypeName } from '../services/storyType';
import { Cover } from './ReadingRow';
import { c as tc, themed } from '../hooks/useTheme';

const ink = '#340931';
const purple = '#9000ca';
const muted = '#765574';
export const pickPageSize = 20;

export function suggestions(stories, history, updates) {
  const read = new Set(history.map(item => item.storyId));
  const shown = new Set([...stories.slice(0, 7), ...updates.slice(0, 4)].map(item => item.id));
  const interests = new Set(stories.filter(item => read.has(item.id))
    .flatMap(item => item.categories.map(c => c.id)));
  const score = item => (read.has(item.id) ? 0 : 4) + (shown.has(item.id) ? 0 : 2)
    + Number(item.categories.some(c => interests.has(c.id)));
  // Giữ nguyên vị trí các trang đã hiển thị khi tải thêm.
  const first = stories.slice(0, pickPageSize);
  const rest = stories.slice(pickPageSize);
  return [...first.sort((a, b) => score(b) - score(a)), ...rest];
}

function genre(item) {
  return item.categories[0]?.name || storyTypeName(item.type);
}

function elapsed(value, now) {
  const minutes = Math.floor((now - Date.parse(value)) / 60000);
  if (!Number.isFinite(minutes)) return '';
  if (minutes < 1) return 'Vừa xong';
  if (minutes < 60) return minutes + ' phút trước';
  if (minutes < 1440) return Math.floor(minutes / 60) + ' giờ trước';
  if (minutes < 43200) return Math.floor(minutes / 1440) + ' ngày trước';
  return new Date(value).toLocaleDateString('vi-VN');
}

export function useMinute() {
  const [now, setNow] = useState(Date.now);
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 60000);
    return () => clearInterval(timer);
  }, []);
  return now;
}

function Title({ label, star, onPress }) {
  return (
    <View style={s.heading}>
      <Text style={s.headingText} numberOfLines={1} adjustsFontSizeToFit>
        {label}{star && <Text style={{ color: tc(purple) }}> ☆</Text>}
      </Text>
      <Pressable accessibilityRole="button" accessibilityLabel={'Xem tất cả ' + label}
        style={s.action} onPress={onPress}>
        <Text style={{ color: tc(purple), fontWeight: '800', fontSize: 14 }}>Xem tất cả</Text>
        <Ionicons name="chevron-forward" size={16} color={tc(purple)} />
      </Pressable>
    </View>
  );
}

export function Pick({ item, width, open, reason }) {
  return (
    <Pressable accessibilityRole="button" accessibilityHint={reason || undefined} onPress={() => open(item)} style={{ width, gap: 4, marginBottom: 14 }}>
      <Cover story={item} style={[s.cover, { width: '100%', aspectRatio: 0.74 }]} />
      <Text numberOfLines={2} style={s.title}>{item.title}</Text>
      <Text numberOfLines={reason ? 2 : 1} style={[s.meta, reason ? { color: tc(purple) } : null]}>{reason || genre(item)}</Text>
    </Pressable>
  );
}

export function UpdateRow({ item, open, now }) {
  return (
    <Pressable accessibilityRole="button" onPress={() => open(item)} style={s.update}>
      <Cover story={item} style={[s.cover, { width: '30%', aspectRatio: 1.5 }]} />
      <View style={{ flex: 1, gap: 4 }}>
        <Text numberOfLines={2} style={s.title}>{item.title}</Text>
        <Text numberOfLines={1} style={s.meta}>{genre(item)}</Text>
        <Text style={{ color: tc(purple), fontWeight: '600', fontSize: 14 }}>
          {item.chapterNumber != null ? 'Chương ' + item.chapterNumber : 'Truyện ngắn'}
        </Text>
      </View>
      <View style={[s.action, { maxWidth: '28%', gap: 3 }]}>
        <Ionicons name="time-outline" color={tc(muted)} size={15} />
        <Text style={{ color: tc(muted), fontSize: 12, flexShrink: 1 }}>{elapsed(item.updatedAt, now)}</Text>
      </View>
    </Pressable>
  );
}

export default function HomeShelves({ picks: all, updates, width, open, show, now, forYou = [] }) {
  // Không lặp lại truyện đã có trong "Dành cho bạn"
  const shown = new Set(forYou.length >= 3 ? forYou.slice(0, 3).map(r => r.story.id) : []);
  const picks = all.filter(item => !shown.has(item.id));
  return (
    <View style={{ marginBottom: 16 }}>
      {forYou.length >= 3 ? (
        <>
          <Title label="Dành cho bạn" onPress={() => router.push('/for-you')} />
          <View style={{ flexDirection: 'row', gap: 8 }}>
            {forYou.slice(0, 3).map(r => <Pick key={r.story.id} item={r.story} reason={r.reason} width={(width - 16) / 3} open={open} />)}
          </View>
          <View style={{ height: 1, backgroundColor: tc('#eaceed'), marginVertical: 6 }} />
        </>
      ) : null}
      <Title label="Có thể bạn sẽ thích" star onPress={() => show('picks')} />
      <View style={{ flexDirection: 'row', gap: 8 }}>
        {picks.slice(0, 3).map(item => <Pick key={item.id} item={item} width={(width - 16) / 3} open={open} />)}
      </View>
      <View style={{ height: 1, backgroundColor: tc('#eaceed'), marginVertical: 6 }} />
      <Title label="Mới cập nhật" onPress={() => show('updates')} />
      {updates.stories.slice(0, 4).map(item => <UpdateRow key={item.id} item={item} open={open} now={now} />)}
      {updates.loading && <ActivityIndicator color={tc(purple)} />}
      {!!updates.error && <Text accessibilityRole="button" style={[s.meta, { paddingVertical: 15 }]} onPress={updates.refresh}>Chưa tải được truyện mới. Chạm để thử lại.</Text>}
      {!updates.loading && !updates.error && !updates.stories.length && <Text style={s.meta}>Chưa có chương mới.</Text>}
    </View>
  );
}

const s = themed(() => StyleSheet.create({
  heading: { flexDirection: 'row', alignItems: 'center', gap: 8, marginVertical: 4 },
  headingText: { color: tc(ink), flex: 1, fontSize: 21, fontWeight: '900' },
  action: { flexDirection: 'row', alignItems: 'center', minHeight: 48 },
  cover: { borderRadius: 11, backgroundColor: tc('#f1e4f5') },
  title: { fontSize: 16, fontWeight: '800', color: tc(ink) },
  meta: { color: tc(muted), fontSize: 13 },
  update: { flexDirection: 'row', alignItems: 'center', gap: 11, paddingVertical: 8,
    borderBottomColor: tc('#ecd9ec'), borderBottomWidth: StyleSheet.hairlineWidth },
}));
