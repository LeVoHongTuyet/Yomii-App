import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import { useState } from 'react';
import { ActivityIndicator, Animated, Image, Pressable, StyleSheet, Text, TextInput, View, useWindowDimensions } from 'react-native';

import { getStories } from '../data/api';
import { bentoLayout, compactNumber, highlightParts } from '../services/explore';
import { storyTypeName, storyTypes } from '../services/storyType';
import BookCover from './BookCover';
import { categoryTheme } from './HomeExtras';
import { useTheme, useThemed } from '../hooks/useTheme';

export const c = {
  night: '#3a1266', moon: '#5a2496', pill: '#52217f', lilac: '#d9c2f5', sun: '#ffcf4a', ink: '#2d0f45',
  soft: '#8a7593', muted: '#a493ad', purple: '#8a2fd6', deep: '#6a1fa8', tint: '#f1e4fd', paper: '#fffaf4',
  mark: '#ffe9a8',
};

export const openStory = (story) => router.push(`/story/${story.id}`);

// Phần đầu tím đậm: lời chào, ô tìm kiếm, từ khóa gợi ý. children: hàng nút bên dưới ô tìm.
// stretch (từ useStretchHeader): cho nền tím giãn ra khi kéo quá đầu trang.
export function Hero({ top, greeting, title, value, onChangeText, onSubmit, onBack, onClear, onFilter, inputRef, stretch, children }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  const [height, setHeight] = useState(300);
  return (
    <View onLayout={(e) => setHeight(e.nativeEvent.layout.height)} style={[s.hero, { paddingTop: top + 14 }]}>
      <Animated.View pointerEvents="none" style={[StyleSheet.absoluteFill, s.heroBg, stretch && { transform: stretch(height) }]}>
        <View style={[s.bubble, { width: 140, height: 140, right: -36, top: -36, backgroundColor: tm.bg(c.moon) }]} />
        {title ? <>
          {/* Linh vật nằm đọc sách cạnh câu chào, cùng kiểu với banner Tủ truyện */}
          <Image source={require('../../assets/story-mascot.png')} resizeMode="contain"
            style={{ position: 'absolute', right: 6, top: top + 22, width: 128, height: 86 }} />
        </> : null}
      </Animated.View>
      {title ? <>
        <Text style={s.greeting}>{greeting}</Text>
        <Text style={s.title}>{title}</Text>
      </> : null}
      <View style={s.search}>
        {onBack
          ? <Pressable accessibilityRole="button" accessibilityLabel="Quay lại Khám phá" hitSlop={10} onPress={onBack}>
              <Ionicons name="arrow-back" size={20} color={tm.fg(c.deep)} />
            </Pressable>
          : <Ionicons name="search" size={19} color={tm.fg(c.purple)} />}
        <TextInput ref={inputRef} accessibilityLabel="Tìm truyện" value={value} onChangeText={onChangeText}
          placeholder="Tìm truyện, tác giả…" placeholderTextColor={tm.fg(c.muted)} returnKeyType="search"
          onSubmitEditing={onSubmit} style={s.input} />
        {value ? (
          <Pressable accessibilityRole="button" accessibilityLabel="Xóa từ khóa" hitSlop={10} onPress={onClear}>
            <Ionicons name="close-circle" size={19} color={tm.fg(c.muted)} />
          </Pressable>
        ) : onFilter ? (
          <Pressable accessibilityRole="button" accessibilityLabel="Lọc truyện" onPress={onFilter} style={s.filter}>
            <Ionicons name="options-outline" size={17} color={tm.fg('#fff')} />
          </Pressable>
        ) : null}
      </View>
      {children}
    </View>
  );
}

export function KeywordPills({ label, words, onPick }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  if (!words.length) return null;
  return (
    <View style={[s.row, { flexWrap: 'wrap', gap: 6, marginTop: 12 }]}>
      <Text style={{ color: tm.fg(c.lilac), fontSize: 12 }}>{label}</Text>
      {words.map((word) => (
        <Pressable key={word} accessibilityRole="button" onPress={() => onPick(word)} style={s.darkPill}>
          <Text style={{ color: tm.fg('#fff'), fontSize: 12 }}>{word}</Text>
        </Pressable>
      ))}
    </View>
  );
}

// Bốc thăm: lấy tổng số truyện rồi mở một truyện ngẫu nhiên
export function LuckyDraw() {
  const tm = useTheme();
  const s = useThemed(sBase);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function draw() {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      const first = await getStories({ size: 1, page: 0 });
      if (!first.totalItems) throw new Error('Chưa có truyện nào.');
      const page = Math.floor(Math.random() * first.totalItems);
      const pick = page ? await getStories({ size: 1, page }) : first;
      openStory(pick.items[0] ?? first.items[0]);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <Pressable accessibilityRole="button" accessibilityState={{ busy }} onPress={draw} style={s.lucky}>
      <View style={s.dice}>
        {busy ? <ActivityIndicator color={tm.fg('#c27a00')} /> : <Ionicons name="dice-outline" size={26} color={tm.fg('#c27a00')} />}
      </View>
      <View style={{ flex: 1 }}>
        <Text style={{ color: tm.fg('#5c3a00'), fontWeight: '800', fontSize: 15 }}>Bốc thăm truyện</Text>
        <Text accessibilityLiveRegion="polite" style={{ color: tm.fg(error ? '#9f2340' : '#8a6200'), fontSize: 12 }}>
          {error || 'Chưa biết đọc gì? Để Yomii chọn giúp'}
        </Text>
      </View>
      <Ionicons name="arrow-forward" size={20} color={tm.fg('#5c3a00')} />
    </Pressable>
  );
}

export function Heading({ title, action, onAction }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  return (
    <View style={[s.row, { justifyContent: 'space-between', marginBottom: 10, marginTop: 22 }]}>
      <Text style={s.heading}>{title}</Text>
      {action ? (
        <Pressable accessibilityRole="button" onPress={onAction} hitSlop={8} style={s.row}>
          <Text style={{ color: tm.fg(c.soft), fontSize: 12.5 }}>{action}</Text>
          <Ionicons name="chevron-forward" size={14} color={tm.fg(c.soft)} />
        </Pressable>
      ) : null}
    </View>
  );
}

const openCategory = (category) =>
  router.push({ pathname: '/category/[id]', params: { id: category.id, name: category.name } });

// Lưới thể loại kiểu bento: ô to, ô nhỏ, ô ngang; bấm "Xem tất cả" để hiện mọi thể loại
export function CategoryBento({ categories }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  const { width } = useWindowDimensions();
  const [all, setAll] = useState(false);
  if (!categories?.length) return null;
  const { tiles, more } = bentoLayout(categories);
  const gap = 8;
  const col = (width - 28 - gap * 2) / 3;
  const row = 66;
  const spots = {
    big: [0, 0, col * 2 + gap, row * 2 + gap],
    small: [[col * 2 + gap * 2, 0], [col * 2 + gap * 2, row + gap], [0, (row + gap) * 2]],
    wide: [col + gap, (row + gap) * 2, col * 2 + gap, row],
  };
  let small = 0;
  const rows = tiles.length > 3 ? 3 : 2;
  return (
    <View>
      <View style={{ height: rows * row + (rows - 1) * gap }}>
        {tiles.map(({ category, size, color: [lightBg, lightFg, lightFaint] }) => {
          const [bg, fg, faint] = [tm.bg(lightBg), tm.fg(lightFg), tm.bg(lightFaint)];
          let box;
          if (size === 'big') { const [left, top, w, h] = spots.big; box = { left, top, width: w, height: h }; }
          else if (size === 'wide') { const [left, top, w, h] = spots.wide; box = { left, top, width: w, height: h }; }
          else { const [left, top] = spots.small[small++]; box = { left, top, width: col, height: row }; }
          const icon = categoryTheme(category.slug)[0].replace('-outline', '');
          const big = size === 'big';
          return (
            <Pressable key={category.id} accessibilityRole="button" accessibilityLabel={`${category.name}, ${category.storyCount ?? 0} truyện`}
              onPress={() => openCategory(category)} style={[s.tile, box, { backgroundColor: bg }]}>
              <Ionicons name={icon} size={big ? 92 : size === 'wide' ? 54 : 40} color={faint}
                style={{ position: 'absolute', right: big ? -8 : -2, bottom: big ? -16 : -8 }} />
              <Text numberOfLines={big ? 2 : 1} style={{ color: fg, fontWeight: '800', fontSize: big ? 19 : 13.5 }}>{category.name}</Text>
              {(big || size === 'wide') && <Text style={{ color: fg, fontSize: 11.5, opacity: 0.85 }}>{category.storyCount ?? 0} truyện</Text>}
            </Pressable>
          );
        })}
      </View>
      {more > 0 && (
        <Pressable accessibilityRole="button" accessibilityState={{ expanded: all }} onPress={() => setAll(!all)} style={s.moreBar}>
          <Text style={{ color: tm.fg(c.deep), fontWeight: '800', fontSize: 13 }}>{all ? 'Thu gọn' : `Xem tất cả thể loại (+${more})`}</Text>
          <Ionicons name={all ? 'chevron-up' : 'chevron-down'} size={15} color={tm.fg(c.deep)} />
        </Pressable>
      )}
      {all && (
        <View style={[s.row, { flexWrap: 'wrap', gap: 8, marginTop: 10 }]}>
          {[...categories].sort((a, b) => a.name.localeCompare(b.name, 'vi')).map((category) => {
            const [icon, lightBg, lightFg] = categoryTheme(category.slug);
            const bg = tm.bg(lightBg);
            const fg = tm.fg(lightFg);
            return (
              <Pressable key={category.id} accessibilityRole="button" onPress={() => openCategory(category)}
                style={[s.row, s.chip, { backgroundColor: bg }]}>
                <Ionicons name={icon} size={14} color={fg} />
                <Text style={{ color: fg, fontWeight: '700', fontSize: 12.5 }}>{category.name}</Text>
                <Text style={{ color: fg, fontSize: 11, opacity: 0.75 }}>{category.storyCount ?? 0}</Text>
              </Pressable>
            );
          })}
        </View>
      )}
    </View>
  );
}

// Bục xếp hạng: hạng 1 ở giữa cao nhất, có vương miện
export function Podium({ stories }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  if (!stories?.length) return null;
  const order = [1, 0, 2].filter((i) => stories[i]);
  const looks = {
    0: { flex: 1.15, block: 66, bg: c.purple, fg: '#fff', size: 26 },
    1: { flex: 1, block: 46, bg: tm.bg('#e7dcfb'), fg: tm.fg('#4b1a8a'), size: 22 },
    2: { flex: 1, block: 34, bg: tm.bg(c.tint), fg: tm.fg(c.deep), size: 20 },
  };
  return (
    <View style={[s.row, { alignItems: 'flex-end', gap: 8 }]}>
      {order.map((i) => {
        const story = stories[i];
        const look = looks[i];
        return (
          <Pressable key={story.id} accessibilityRole="button" accessibilityLabel={`Hạng ${i + 1}: ${story.title}`}
            onPress={() => openStory(story)} style={{ flex: look.flex, alignItems: 'center' }}>
            {i === 0 && <Ionicons name="trophy" size={20} color={tm.fg('#e0a400')} />}
            <View style={{ width: i === 0 ? '78%' : '70%' }}>
              <BookCover story={story} />
            </View>
            <Text numberOfLines={2} style={[s.podiumTitle]}>{story.title}</Text>
            <Text style={{ color: tm.fg(c.soft), fontSize: 11 }}>{compactNumber(story.viewCount)} lượt xem</Text>
            <View style={[s.block, { height: look.block, backgroundColor: look.bg }]}>
              <Text style={{ color: look.fg, fontSize: look.size, fontWeight: '900' }}>{i + 1}</Text>
            </View>
          </Pressable>
        );
      })}
    </View>
  );
}

const kinds = [
  { tab: 1, icon: 'images-outline', color: '#ffcf4a', title: storyTypes.COMIC, note: 'Xem hình' },
  { tab: 2, icon: 'book-outline', color: '#8fd3b6', title: storyTypes.NOVEL, note: 'Đọc, nghe' },
  { tab: 3, icon: 'timer-outline', color: '#ff8fb1', title: '5 phút', note: 'Truyện ngắn' },
];

export function ReadingKinds({ onPick }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  return (
    <View style={[s.row, { gap: 8 }]}>
      {kinds.map((kind) => (
        <Pressable key={kind.tab} accessibilityRole="button" onPress={() => onPick(kind.tab)} style={s.kind}>
          <Ionicons name={kind.icon} size={23} color={kind.color} />
          <Text style={{ color: tm.fg('#fff'), fontWeight: '800', fontSize: 13.5, marginTop: 8 }}>{kind.title}</Text>
          <Text style={{ color: tm.fg('#cdb6e3'), fontSize: 11.5 }}>{kind.note}</Text>
        </Pressable>
      ))}
    </View>
  );
}

export function Highlighted({ text, keyword, style, numberOfLines }) {
  const tm = useTheme();
  return (
    <Text numberOfLines={numberOfLines} style={style}>
      {highlightParts(text, keyword).map((part, i) => (
        part.match ? <Text key={i} style={{ backgroundColor: tm.bg(c.mark) }}>{part.text}</Text> : part.text
      ))}
    </Text>
  );
}

// Kết quả đầu tiên hiện to, kèm tóm tắt
export function TopResult({ story, keyword, badge, onPress }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  const done = /hoàn/i.test(story.status ?? '');
  return (
    <Pressable accessibilityRole="button" onPress={onPress} style={s.topCard}>
      <View style={{ width: 92 }}>
        <BookCover story={story} />
        {badge ? <View style={s.badge}><Text style={{ color: tm.fg('#4a2c00'), fontSize: 10, fontWeight: '800' }}>{badge}</Text></View> : null}
      </View>
      <View style={{ flex: 1, minWidth: 0, paddingTop: 8 }}>
        <Highlighted text={story.title} keyword={keyword} numberOfLines={2}
          style={{ color: tm.fg(c.ink), fontWeight: '900', fontSize: 16.5, lineHeight: 21 }} />
        {!!story.authorName && <Text numberOfLines={1} style={{ color: tm.fg(c.soft), fontSize: 12.5, marginTop: 2 }}>{story.authorName}</Text>}
        {!!story.summary && <Text numberOfLines={3} style={{ color: tm.fg('#5b4a66'), fontSize: 12.5, lineHeight: 18, marginTop: 6 }}>{story.summary}</Text>}
        <View style={[s.row, { gap: 10, marginTop: 8, flexWrap: 'wrap' }]}>
          <Text style={s.meta}><Ionicons name="eye-outline" size={12} /> {compactNumber(story.viewCount)}</Text>
          <Text style={s.meta}>{storyTypeName(story.type)}{story.hasChapters ? '' : ' · Ngắn'}</Text>
          {!!story.status && <Text style={[s.meta, { color: tm.fg(done ? c.soft : '#1d9e75') }]}>● {story.status}</Text>}
        </View>
      </View>
    </Pressable>
  );
}

export function GridResult({ story, keyword, width, onPress }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  return (
    <Pressable accessibilityRole="button" onPress={onPress} style={{ width }}>
      <BookCover story={story} />
      <Highlighted text={story.title} keyword={keyword} numberOfLines={2}
        style={{ color: tm.fg(c.ink), fontWeight: '800', fontSize: 13, lineHeight: 17, minHeight: 34 }} />
      <Text numberOfLines={1} style={[s.meta, { marginTop: 2 }]}>
        {story.type === 'NOVEL' ? 'Chữ' : 'Tranh'} · {compactNumber(story.viewCount)} lượt xem
      </Text>
    </Pressable>
  );
}

const sBase = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  hero: { paddingHorizontal: 16, paddingBottom: 20 },
  heroBg: { backgroundColor: c.night, borderBottomLeftRadius: 30, borderBottomRightRadius: 30, overflow: 'hidden' },
  bubble: { position: 'absolute', borderRadius: 999 },
  greeting: { color: c.lilac, fontSize: 12.5 },
  title: { color: '#fff', fontSize: 29, fontWeight: '900', lineHeight: 34, marginTop: 2, marginBottom: 14 },
  search: { flexDirection: 'row', alignItems: 'center', gap: 9, backgroundColor: '#fff', borderRadius: 18, paddingLeft: 13, paddingRight: 6, minHeight: 48 },
  input: { flex: 1, color: c.ink, fontSize: 15, paddingVertical: 10, outlineStyle: 'none' },
  filter: { width: 34, height: 34, borderRadius: 11, backgroundColor: c.purple, alignItems: 'center', justifyContent: 'center' },
  darkPill: { backgroundColor: c.pill, paddingHorizontal: 11, paddingVertical: 5, borderRadius: 13 },
  lucky: { flexDirection: 'row', alignItems: 'center', gap: 12, backgroundColor: '#ffe9a8', borderRadius: 20, padding: 13 },
  dice: { width: 48, height: 48, borderRadius: 15, backgroundColor: '#fff', alignItems: 'center', justifyContent: 'center', transform: [{ rotate: '-8deg' }] },
  heading: { color: c.ink, fontSize: 19, fontWeight: '900' },
  tile: { position: 'absolute', borderRadius: 20, padding: 12, overflow: 'hidden' },
  moreBar: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 4, marginTop: 8, minHeight: 40, borderRadius: 14, backgroundColor: c.tint },
  chip: { gap: 5, paddingHorizontal: 11, paddingVertical: 7, borderRadius: 14 },
  podiumTitle: { color: c.ink, fontWeight: '800', fontSize: 12, lineHeight: 15, textAlign: 'center', minHeight: 30 },
  block: { alignSelf: 'stretch', marginTop: 6, borderTopLeftRadius: 14, borderTopRightRadius: 14, alignItems: 'center', justifyContent: 'center' },
  kind: { flex: 1, backgroundColor: c.ink, borderRadius: 18, padding: 12 },
  meta: { color: c.soft, fontSize: 11.5 },
  topCard: { flexDirection: 'row', gap: 12, backgroundColor: '#fff', borderRadius: 20, padding: 12, paddingTop: 0, marginBottom: 6, borderWidth: 1, borderColor: '#ead9f5' },
  badge: { position: 'absolute', left: 6, top: 16, backgroundColor: c.sun, paddingHorizontal: 6, paddingVertical: 1, borderRadius: 7 },
});
