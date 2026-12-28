import Ionicons from '@expo/vector-icons/Ionicons';
import { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { storyTypeName } from '../services/storyType';
import BookCover, { BookCaption } from './BookCover';
import { Cover } from './ReadingRow';
import { useTheme, useThemed } from '../hooks/useTheme';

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

function Title({ label, onPress }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  return (
    <View style={s.heading}>
      <Text style={s.headingText} numberOfLines={1} adjustsFontSizeToFit>{label}</Text>
      <Pressable accessibilityRole="button" accessibilityLabel={'Xem tất cả ' + label}
        style={s.action} onPress={onPress}>
        <Text style={{ color: tm.fg(purple), fontWeight: '800', fontSize: 14 }}>Xem tất cả</Text>
        <Ionicons name="chevron-forward" size={16} color={tm.fg(purple)} />
      </Pressable>
    </View>
  );
}

export function Pick({ item, width, open }) {
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={item.title} onPress={() => open(item)}
      style={{ width, marginBottom: 14 }}>
      <BookCover story={item} />
      <BookCaption title={item.title} meta={genre(item)} icon="pricetag-outline" />
    </Pressable>
  );
}

export function UpdateRow({ item, open, now }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  return (
    <Pressable accessibilityRole="button" onPress={() => open(item)} style={s.update}>
      <Cover story={item} style={[s.cover, { width: '30%', aspectRatio: 1.5 }]} />
      <View style={{ flex: 1, gap: 4 }}>
        <Text numberOfLines={2} style={s.title}>{item.title}</Text>
        <Text numberOfLines={1} style={s.meta}>{genre(item)}</Text>
        <Text style={{ color: tm.fg(purple), fontWeight: '600', fontSize: 14 }}>
          {item.chapterNumber != null ? 'Chương ' + item.chapterNumber : 'Truyện ngắn'}
        </Text>
      </View>
      <View style={[s.action, { maxWidth: '28%', gap: 3 }]}>
        <Ionicons name="time-outline" color={tm.fg(muted)} size={15} />
        <Text style={{ color: tm.fg(muted), fontSize: 12, flexShrink: 1 }}>{elapsed(item.updatedAt, now)}</Text>
      </View>
    </Pressable>
  );
}

function UpdateBook({ item, width, open, now }) {
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={item.title} onPress={() => open(item)} style={{ width }}>
      <BookCover story={item} />
      <BookCaption title={item.title} meta={elapsed(item.updatedAt, now)} icon="time-outline" />
    </Pressable>
  );
}

// Hàng sách mới cập nhật cuộn ngang, có nút mũi tên để lướt sang các cuốn tiếp theo
function UpdateShelf({ items, width, open, now }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  const list = useRef(null);
  const [offset, setOffset] = useState(0);
  const [contentWidth, setContentWidth] = useState(0);
  const bookWidth = (width - 20) / 2.85;
  const step = bookWidth + 10;
  const atEnd = offset + width >= contentWidth - 4;
  return (
    <View>
      <ScrollView
        ref={list}
        horizontal
        showsHorizontalScrollIndicator={false}
        snapToInterval={step}
        decelerationRate="fast"
        scrollEventThrottle={32}
        onScroll={(e) => setOffset(e.nativeEvent.contentOffset.x)}
        onContentSizeChange={(w) => setContentWidth(w)}
        contentContainerStyle={{ gap: 10, paddingLeft: 2, paddingRight: 12 }}
      >
        {items.map((item) => (
          <UpdateBook key={item.id} item={item} width={bookWidth} open={open} now={now} />
        ))}
      </ScrollView>
      {items.length > 3 && !atEnd ? (
        <Pressable accessibilityRole="button" accessibilityLabel="Xem các truyện tiếp theo"
          onPress={() => list.current?.scrollTo({ x: offset + step * 2, animated: true })}
          // Đặt giữa chiều cao bìa sách
          style={[s.next, { top: 10 + bookWidth / 0.72 / 2 - 16 }]}>
          <Ionicons name="chevron-forward" size={18} color={tm.fg(purple)} />
        </Pressable>
      ) : null}
    </View>
  );
}

export default function HomeShelves({ picks, updates, width, open, show, now }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  return (
    <View style={{ marginBottom: 16 }}>
      <Title label="Có thể bạn sẽ thích" onPress={() => show('picks')} />
      <View style={{ flexDirection: 'row', gap: 8 }}>
        {picks.slice(0, 3).map(item => <Pick key={item.id} item={item} width={(width - 16) / 3} open={open} />)}
      </View>
      <Title label="Mới cập nhật" onPress={() => show('updates')} />
      {updates.stories.length > 0 && <UpdateShelf items={updates.stories.slice(0, 8)} width={width} open={open} now={now} />}
      {updates.loading && <ActivityIndicator color={tm.fg(purple)} />}
      {!!updates.error && <Text accessibilityRole="button" style={[s.meta, { paddingVertical: 15 }]} onPress={updates.refresh}>Chưa tải được truyện mới. Chạm để thử lại.</Text>}
      {!updates.loading && !updates.error && !updates.stories.length && <Text style={s.meta}>Chưa có chương mới.</Text>}
    </View>
  );
}

const sBase = StyleSheet.create({
  metaRow: { flexDirection: 'row', alignItems: 'center', gap: 4 },
  next: { position: 'absolute', right: 2, width: 32, height: 32, borderRadius: 16,
    alignItems: 'center', justifyContent: 'center', backgroundColor: '#fffffff2',
    borderWidth: 1, borderColor: '#e6d2f7',
    shadowColor: '#5b2a86', shadowOpacity: 0.2, shadowRadius: 5, shadowOffset: { width: 0, height: 2 }, elevation: 3 },
  heading: { flexDirection: 'row', alignItems: 'center', gap: 8, minHeight: 48, marginTop: 14, marginBottom: 2 },
  headingText: { color: '#2d0f45', flex: 1, fontSize: 20, fontWeight: '900' },
  action: { flexDirection: 'row', alignItems: 'center', minHeight: 48 },
  cover: { borderRadius: 11, backgroundColor: '#f1e4f5' },
  title: { fontSize: 16, fontWeight: '800', color: ink },
  meta: { color: muted, fontSize: 13 },
  update: { flexDirection: 'row', alignItems: 'center', gap: 11, paddingVertical: 8,
    borderBottomColor: '#ecd9ec', borderBottomWidth: StyleSheet.hairlineWidth },
});
