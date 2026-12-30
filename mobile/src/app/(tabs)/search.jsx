import Ionicons from '@expo/vector-icons/Ionicons';
import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, Animated, FlatList, Pressable, ScrollView, StyleSheet, Text, View, useWindowDimensions } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import {
  CategoryBento, GridResult, Heading, Hero, KeywordPills, LuckyDraw, Podium, ReadingKinds, TopResult, c, openStory,
} from '../../components/Explore';
import { getCategories, getStories } from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import { useLoad } from '../../hooks/useLoad';
import { useStories } from '../../hooks/useStories';
import { useStretchHeader } from '../../hooks/useStretchHeader';
import { rememberSearch } from '../../services/explore';
import * as storage from '../../services/storage';
import { useTabBarSpace } from '../../components/FloatingTabBar';
import { useTheme, useThemed } from '../../hooks/useTheme';

const RECENT_KEY = 'yomii_recent_searches';
const SUGGESTED = ['cậu bé', 'bà', 'bài hát', 'cây'];
const TABS = [
  { label: 'Tất cả', filter: {} },
  { label: 'Tranh', filter: { type: 'COMIC' } },
  { label: 'Chữ', filter: { type: 'NOVEL' } },
  { label: 'Ngắn', filter: { hasChapters: false } },
];
const SORTS = [
  { key: 'views', label: 'Xem nhiều' },
  { key: 'new', label: 'Mới nhất' },
];

export default function Explore() {
  const tm = useTheme();
  const tabSpace = useTabBarSpace();
  const { top } = useSafeAreaInsets();
  const { user } = useAuth();
  const header = useStretchHeader();
  const [text, setText] = useState('');
  const [keyword, setKeyword] = useState('');
  // browsing: đang xem danh sách kết quả (có từ khóa, hoặc bấm "Đọc theo kiểu" / "Xem hết")
  const [browsing, setBrowsing] = useState(false);
  const [tab, setTab] = useState(0);
  const [sort, setSort] = useState('views');
  const [recent, setRecent] = useState([]);
  const input = useRef(null);
  const { data: categories } = useLoad(useCallback(() => getCategories(), []));
  const { data: ranking } = useLoad(useCallback(() => getStories({ sort: 'views', size: 3 }), []));

  useEffect(() => {
    storage.getItemAsync(RECENT_KEY).then((saved) => saved && setRecent(JSON.parse(saved))).catch(() => {});
  }, []);

  // Đợi ngừng gõ rồi mới tìm
  useEffect(() => {
    const timer = setTimeout(() => setKeyword(text.trim()), 400);
    return () => clearTimeout(timer);
  }, [text]);

  function remember(word) {
    const next = rememberSearch(recent, word);
    if (next === recent) return;
    setRecent(next);
    storage.setItemAsync(RECENT_KEY, JSON.stringify(next)).catch(() => {});
  }

  function search(word) {
    setText(word);
    setKeyword(word);
    remember(word);
  }

  function browse(nextTab, nextSort = 'views') {
    setTab(nextTab);
    setSort(nextSort);
    setBrowsing(true);
  }

  function back() {
    setText('');
    setKeyword('');
    setBrowsing(false);
    setTab(0);
  }

  const searching = browsing || !!text.trim();
  if (searching) {
    return (
      <Results top={top} text={text} setText={setText} keyword={keyword} tab={tab} setTab={setTab} sort={sort}
        setSort={setSort} onBack={back} onClear={() => { setText(''); setKeyword(''); input.current?.focus(); }}
        onSubmit={() => remember(text)} onOpen={(story) => { remember(keyword); openStory(story); }} inputRef={input} />
    );
  }

  const name = user?.firstName || user?.username;
  return (
    <Animated.ScrollView style={{ flex: 1, backgroundColor: tm.bg(c.paper) }} contentContainerStyle={{ paddingBottom: tabSpace }}
      keyboardShouldPersistTaps="handled" scrollEventThrottle={16} onScroll={header.onScroll}>
      <Hero top={top} stretch={header.stretch} greeting={name ? `Xin chào, ${name}` : 'Xin chào, bạn nhỏ'} title={'Hôm nay\nđọc gì nhỉ?'}
        value={text} onChangeText={setText} onClear={() => setText('')} onFilter={() => browse(0)} inputRef={input}>
        <KeywordPills label={recent.length ? 'Gần đây:' : 'Hay tìm:'} words={(recent.length ? recent : SUGGESTED).slice(0, 4)} onPick={search} />
      </Hero>
      <View style={{ paddingHorizontal: 14, paddingTop: 16 }}>
        <LuckyDraw />
        <Heading title="Chọn thế giới của bạn" />
        <CategoryBento categories={categories} />
        <Heading title="Bảng vàng" action="Xem hết" onAction={() => browse(0, 'views')} />
        <Podium stories={ranking?.items} />
        <Heading title="Đọc theo kiểu" />
        <ReadingKinds onPick={(t) => browse(t)} />
      </View>
    </Animated.ScrollView>
  );
}

function Results({ top, text, setText, keyword, tab, setTab, sort, setSort, onBack, onClear, onSubmit, onOpen, inputRef }) {
  const tm = useTheme();
  const styles = useThemed(stylesBase);
  const tabSpace = useTabBarSpace();
  const { width } = useWindowDimensions();
  const { stories, loading, error, refresh, loadMore } = useStories({ keyword, sort, size: 15, ...TABS[tab].filter });
  const [counts, setCounts] = useState({});

  // Số truyện của từng tab theo từ khóa đang tìm
  useEffect(() => {
    let active = true;
    Promise.all(TABS.map((t) => getStories({ keyword, size: 1, ...t.filter }).then((p) => p.totalItems).catch(() => null)))
      .then((totals) => active && setCounts({ keyword, totals }));
    return () => { active = false; };
  }, [keyword]);

  const totals = counts.keyword === keyword ? counts.totals : [];
  const [first, ...rest] = stories;
  const gap = 10;
  const cell = (width - 28 - gap * 2) / 3;
  const nextSort = SORTS.find((s) => s.key !== sort);

  return (
    <View style={{ flex: 1, backgroundColor: tm.bg(c.paper) }}>
      <Hero top={top} value={text} onChangeText={setText} onBack={onBack} onClear={onClear} onSubmit={onSubmit} inputRef={inputRef}>
        <ScrollView horizontal showsHorizontalScrollIndicator={false} style={{ marginTop: 12 }} contentContainerStyle={{ gap: 6 }}>
          {TABS.map((t, i) => {
            const active = i === tab;
            return (
              <Pressable key={t.label} accessibilityRole="tab" accessibilityState={{ selected: active }} onPress={() => setTab(i)}
                style={[styles.tab, active && { backgroundColor: tm.bg(c.sun) }]}>
                <Text style={{ color: active ? '#4a2c00' : '#fff', fontWeight: active ? '800' : '600', fontSize: 12.5 }}>
                  {t.label}{totals[i] != null ? ` · ${totals[i]}` : ''}
                </Text>
              </Pressable>
            );
          })}
          <Pressable accessibilityRole="button" accessibilityLabel={`Đang xếp theo ${SORTS.find((s) => s.key === sort).label}, bấm để đổi sang ${nextSort.label}`}
            onPress={() => setSort(nextSort.key)} style={[styles.tab, { flexDirection: 'row', alignItems: 'center', gap: 4 }]}>
            <Ionicons name="swap-vertical" size={14} color={tm.fg('#fff')} />
            <Text style={{ color: tm.fg('#fff'), fontSize: 12.5 }}>{SORTS.find((s) => s.key === sort).label}</Text>
          </Pressable>
        </ScrollView>
      </Hero>
      {error ? (
        <Pressable accessibilityRole="button" onPress={refresh} style={styles.error}>
          <Text style={{ color: tm.fg('#9f2340') }}>{error}</Text>
          <Text style={{ color: tm.fg('#9f2340'), fontWeight: '800', marginTop: 2 }}>Chạm để thử lại</Text>
        </Pressable>
      ) : null}
      <FlatList
        data={rest}
        keyExtractor={(story) => String(story.id)}
        numColumns={3}
        columnWrapperStyle={{ gap }}
        contentContainerStyle={{ padding: 14, paddingBottom: tabSpace }}
        keyboardShouldPersistTaps="handled"
        keyboardDismissMode="on-drag"
        ListHeaderComponent={first ? (
          <View style={{ marginBottom: 4 }}>
            <TopResult story={first} keyword={keyword} badge={keyword ? 'Khớp nhất' : sort === 'views' ? 'Top 1' : 'Mới nhất'}
              onPress={() => onOpen(first)} />
          </View>
        ) : null}
        renderItem={({ item }) => <GridResult story={item} keyword={keyword} width={cell} onPress={() => onOpen(item)} />}
        onEndReached={loadMore}
        onEndReachedThreshold={0.4}
        ListEmptyComponent={!loading && !error && !first ? (
          <View style={{ alignItems: 'center', gap: 8, marginTop: 50 }}>
            <Ionicons name="search-outline" size={34} color={tm.fg('#c3a6dd')} />
            <Text style={{ color: tm.fg(c.soft), textAlign: 'center' }}>
              {keyword ? `Không tìm thấy truyện nào cho “${keyword}”.` : 'Chưa có truyện nào.'}
            </Text>
          </View>
        ) : null}
        ListFooterComponent={loading ? <ActivityIndicator color={tm.fg(c.purple)} style={{ marginTop: 16 }} /> : null}
      />
    </View>
  );
}

const stylesBase = StyleSheet.create({
  tab: { backgroundColor: c.pill, paddingHorizontal: 12, minHeight: 32, justifyContent: 'center', borderRadius: 14 },
  error: { margin: 14, marginBottom: 0, padding: 14, borderRadius: 14, backgroundColor: '#fdecef' },
});
