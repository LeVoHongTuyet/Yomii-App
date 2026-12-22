import { Ionicons } from '@expo/vector-icons';
import { LinearGradient } from 'expo-linear-gradient';
import { router, Stack, useFocusEffect, useLocalSearchParams } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Alert, Animated, Image, Pressable, Share, StyleSheet, TextInput, View, useWindowDimensions } from 'react-native';
import Text from '../../components/ThemedText';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import Status from '../../components/Status';
import { Details, Showcase, ink, paper, purple } from '../../components/StoryShowcase';
import { getChapters, getStory } from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import { useHistory, useHistoryKey, rememberVisit, syncLibrary } from '../../hooks/useHistory';
import { loadMarked } from '../../hooks/useNarration';
import { useReadChapters } from '../../hooks/useReadChapters';
import { findChapters } from '../../services/readChapters';
import { useLoad } from '../../hooks/useLoad';
import { c as tc, themed } from '../../hooks/useTheme';

const row = { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 6 };
const hit = { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' };

function Toolbar({ story, compact }) {
  const { top } = useSafeAreaInsets();
  const color = compact ? tc(ink) : tc('#fff');
  const back = () => router.canGoBack() ? router.back() : router.replace('/');
  const share = () => Share.share({
    message: [story.title, story.authorName, 'yomii://story/' + story.id].filter(Boolean).join('\n'),
  }).catch(e => Alert.alert('Không thể chia sẻ', e.message));
  return (
    <View style={[row, { paddingTop: top, paddingHorizontal: 6, backgroundColor: compact ? tc(paper) : 'transparent' }]}>
      <Pressable accessibilityRole="button" accessibilityLabel="Quay lại" style={hit} onPress={back}>
        <Ionicons name="arrow-back" size={26} color={color} />
      </Pressable>
      <Text numberOfLines={1} style={{ flex: 1, fontSize: compact ? 17 : 24, fontWeight: '900', color, textAlign: compact ? 'left' : 'center' }}>
        {compact ? story?.title || 'Chi tiết truyện' : 'Yomii'}
      </Text>
      {story && <Pressable accessibilityRole="button" accessibilityLabel="Chia sẻ truyện" style={hit} onPress={share}>
        <Ionicons name="arrow-redo" size={24} color={color} />
      </Pressable>}
    </View>
  );
}

function Follow({ id }) {
  const { user, ready, getActivity, setFavorite } = useAuth();
  const [following, setFollowing] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(false);
  const load = useCallback(() => {
    let active = true;
    if (user) getActivity().then(data => {
      if (!active) return;
      setFollowing(data.favorites.some(f => f.storyId === id));
      setError(false);
    }).catch(() => { if (active) setError(true); });
    return () => { active = false; };
  }, [getActivity, user, id]);
  useFocusEffect(load);

  async function toggle() {
    if (!user) return router.push({ pathname: '/login', params: { fromStory: id } });
    if (error) {
      setError(false);
      load();
      return;
    }
    setBusy(true);
    try {
      setFollowing(await setFavorite(id, !following));
    } catch (e) {
      Alert.alert('Chưa cập nhật được yêu thích', e.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <Pressable onPress={toggle} disabled={!ready || busy || (!!user && following === null && !error)}
      accessibilityRole="button" accessibilityLabel={following ? 'Bỏ theo dõi' : 'Theo dõi'}
      style={[row, { borderWidth: 1.5, borderColor: tc(purple), borderRadius: 30, paddingHorizontal: 12, minHeight: 48, backgroundColor: following ? tc('#f3e4ff') : tc('#fff') }]}>
      <Ionicons name={following ? 'heart' : 'heart-outline'} color={tc(purple)} size={21} />
      <Text style={{ color: tc(purple), fontWeight: '700' }}>
        {error ? 'Thử lại' : busy || (user && following === null) ? '…' : following ? 'Đã theo dõi' : 'Theo dõi'}
      </Text>
    </Pressable>
  );
}

function StoryPage({ detail, chapters }) {
  const { story, description } = detail;
  const { width } = useWindowDimensions();
  const { top, bottom } = useSafeAreaInsets();
  const [scrollY] = useState(() => new Animated.Value(0));
  const book = Math.min(width * 0.38, 185);
  const coverHeight = book / 0.69 + 15;
  const backdropHeight = top + 48 + coverHeight;
  // Khi kéo quá đầu trang, neo mép trên và phóng ảnh vừa đủ để phủ phần kéo thêm.
  const translateY = scrollY.interpolate({
    inputRange: [-backdropHeight, 0, coverHeight],
    outputRange: [backdropHeight / 2, 0, -coverHeight],
    extrapolateRight: 'clamp',
  });
  const scale = scrollY.interpolate({
    inputRange: [-backdropHeight, 0], outputRange: [2, 1], extrapolateRight: 'clamp',
  });
  const { history } = useHistory();
  const historyKey = useHistoryKey();
  const { user, exchangeLibrary } = useAuth();
  const genre = story.categories[0]?.name;
  useFocusEffect(useCallback(() => {
    if (historyKey) {
      rememberVisit(historyKey, story.id, genre)
        .then(() => syncLibrary(historyKey, exchangeLibrary)).catch(() => {});
    }
  }, [historyKey, story.id, genre, exchangeLibrary]));
  const readerId = user?.id ?? user?.username ?? 'guest';
  const [marked, setMarked] = useState(() => new Set());
  // Tải lại mỗi lần quay về từ màn đọc, nơi người đọc đánh dấu chương.
  useFocusEffect(useCallback(() => {
    let live = true;
    loadMarked(readerId, story.id).then(ids => { if (live) setMarked(ids); }).catch(console.warn);
    return () => { live = false; };
  }, [readerId, story.id]));
  const read = useReadChapters(historyKey, story.id);
  const [query, setQuery] = useState('');
  const [compact, setCompact] = useState(false);
  const [showChapters, setShowChapters] = useState(false);
  const list = useRef(null);
  const offset = useRef(0);
  const headerHeight = useRef(0);
  useEffect(() => {
    const listener = scrollY.addListener(({ value }) => {
      offset.current = value;
      setCompact(value > coverHeight - 40);
    });
    return () => scrollY.removeListener(listener);
  }, [scrollY, coverHeight]);
  const saved = history.find(entry => entry.storyId === story.id);
  const current = chapters.find(c => c.id === saved?.id);
  const next = current || chapters[0];
  const open = c => router.push({ pathname: '/chapter/[id]', params: { id: c.id, type: story.type } });
  const tabs = ['Chi tiết', `Chương (${chapters.length})`];
  function switchTab(value) {
    if (offset.current > headerHeight.current) {
      list.current?.scrollToOffset({ offset: headerHeight.current, animated: false });
    }
    setShowChapters(value);
  }
  // Truyện dài mới cần ô tìm chương.
  const searchable = chapters.length >= 8;
  const found = searchable ? findChapters(chapters, query) : chapters;
  const readCount = chapters.filter(c => read.has(String(c.id))).length;
  const chapterRows = !chapters.length ? ['empty'] : [...(searchable ? ['search'] : []), ...(found.length ? found : ['none'])];
  const rows = ['header', 'tabs', ...(showChapters ? chapterRows : ['details'])];

  function render({ item }) {
    if (item === 'header') return (
      <View onLayout={e => { headerHeight.current = e.nativeEvent.layout.height; }}>
        <Showcase story={story} book={book} />
      </View>
    );
    if (item === 'tabs') return (
      <View style={[row, { backgroundColor: tc(paper), borderBottomWidth: 1, borderColor: tc('#e4cdde') }]}>
        {tabs.map((title, index) => {
          const active = showChapters === Boolean(index);
          return (
            <Pressable accessibilityRole="tab" accessibilityState={{ selected: active }} key={title}
              style={{ flex: 1, alignItems: 'center', paddingVertical: 13 }} onPress={() => switchTab(Boolean(index))}>
              <Text style={{ fontSize: 18, fontWeight: '800', color: active ? tc(purple) : tc('#987695') }}>{title}</Text>
              {active && <View style={[row, { position: 'absolute', bottom: -5, gap: 2 }]}>
                <View style={styles.line} /><Ionicons name="paw" color={tc(purple)} size={16} /><View style={styles.line} />
              </View>}
            </Pressable>
          );
        })}
      </View>
    );
    // Thu gọn bình luận từ cuối danh sách thì cuộn về đầu mục bình luận, ngay dưới thanh tab.
    if (item === 'details') return <Details story={story} description={description} width={width}
      onCollapse={y => list.current?.scrollToOffset({ offset: headerHeight.current + y, animated: true })} />;
    if (item === 'empty') return <Text style={{ color: tc(ink), padding: 20 }}>Chưa có chương nào.</Text>;
    if (item === 'none') return <Text style={{ color: tc('#85627c'), padding: 20 }}>Không có chương nào khớp “{query.trim()}”.</Text>;
    if (item === 'search') return (
      <View style={{ paddingHorizontal: 16, paddingTop: 12, paddingBottom: 8, gap: 6, backgroundColor: tc(paper) }}>
        <View style={[row, { borderWidth: 1, borderColor: tc('#e4cdde'), borderRadius: 24, paddingLeft: 14, backgroundColor: tc('#fff') }]}>
          <Ionicons name="search" size={19} color={tc('#996b96')} />
          <TextInput value={query} onChangeText={setQuery} placeholder="Tìm chương theo số hoặc tên"
            placeholderTextColor={tc('#85627c')} accessibilityLabel="Tìm chương" returnKeyType="search"
            keyboardType="default" autoCorrect={false}
            style={{ flex: 1, minHeight: 46, color: tc(ink), fontSize: 16 }} />
          {!!query && <Pressable accessibilityRole="button" accessibilityLabel="Xóa tìm kiếm" onPress={() => setQuery('')} style={hit}>
            <Ionicons name="close-circle" size={20} color={tc('#996b96')} />
          </Pressable>}
        </View>
        <Text style={{ color: tc('#85627c'), fontSize: 13 }}>
          {query.trim() ? `Tìm thấy ${found.length} chương` : `Đã đọc ${readCount}/${chapters.length} chương`}
        </Text>
      </View>
    );
    const selected = item.id === current?.id;
    const flagged = marked.has(String(item.id));
    const done = read.has(String(item.id));
    return (
      <Pressable accessibilityRole="button" accessibilityState={{ selected }} onPress={() => open(item)}
        accessibilityLabel={`Chương ${item.number}${item.title ? ': ' + item.title : ''}${selected ? ', đang đọc' : done ? ', đã đọc' : ''}${flagged ? ', đã đánh dấu' : ''}`} style={[row, { padding: 17, gap: 10, backgroundColor: selected ? tc('#f6eaff') : tc(paper), borderBottomWidth: 1, borderColor: tc('#f1e2eb') }]}>
        <Ionicons name={selected ? 'book' : done ? 'checkmark-circle' : 'book-outline'} size={20} color={done && !selected ? tc('#2e9d6a') : tc(purple)} />
        <Text style={{ flex: 1, color: selected ? tc(purple) : done ? tc('#8a6d86') : tc(ink), lineHeight: 22, fontSize: 16, fontWeight: '600' }}>
          Chương {item.number}{item.title ? ': ' + item.title : ''}
        </Text>
        {flagged && <Ionicons name="bookmark" size={19} color={tc('#e0436e')} />}
        <Ionicons name="chevron-forward" size={19} color={tc('#996b96')} />
      </Pressable>
    );
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc(paper) }}>
      <Stack.Screen options={{ statusBarStyle: compact ? 'dark' : 'light' }} />
      <Animated.View pointerEvents="none" style={{
        position: 'absolute', top: 0, width: '100%', height: backdropHeight,
        backgroundColor: tc('#43215c'), transform: [{ translateY }, { scale }],
      }}>
        {!!story.coverImage && <Image source={{ uri: story.coverImage }} blurRadius={4} style={StyleSheet.absoluteFill} />}
        <LinearGradient colors={[tc('#210d43db'), tc('#45247840'), tc('#451450e6')]} style={StyleSheet.absoluteFill} />
      </Animated.View>
      <Toolbar story={story} compact={compact} />
      <Animated.FlatList ref={list} data={rows} renderItem={render} stickyHeaderIndices={[1]}
        keyboardShouldPersistTaps="handled"
        contentInsetAdjustmentBehavior="never"
        removeClippedSubviews={false} showsVerticalScrollIndicator={false}
        keyExtractor={item => typeof item === 'string' ? item : String(item.id)}
        onScroll={Animated.event([{ nativeEvent: { contentOffset: { y: scrollY } } }], {
          useNativeDriver: true,
        })} scrollEventThrottle={16} contentContainerStyle={{ paddingBottom: 18 }} />
      <View style={[row, styles.footer, { paddingBottom: Math.max(12, bottom) }]}>
        <Pressable accessibilityRole="button" disabled={!next} onPress={() => open(next)} style={{ flex: 1 }}>
          <LinearGradient colors={next ? [tc('#9027de'), tc('#5814ac')] : [tc('#b99ec9'), tc('#997ca7')]} style={[row, { minHeight: 48, paddingHorizontal: 9, borderRadius: 30 }]}>
            <Ionicons name="book-outline" size={21} color="white" />
            <Text adjustsFontSizeToFit numberOfLines={1} style={{ flexShrink: 1, color: 'white', fontSize: 16, fontWeight: '800' }}>
              {next ? (current ? 'Đọc tiếp' : 'Đọc ngay') + (story.hasChapters ? ' · Chương ' + next.number : '') : 'Chưa có chương'}
            </Text>
          </LinearGradient>
        </Pressable>
        <Follow key={user?.id ?? user?.username ?? 'guest'} id={story.id} />
      </View>
    </View>
  );
}

export default function StoryDetail() {
  const { id } = useLocalSearchParams();
  const fetcher = useCallback(() => Promise.all([getStory(id), getChapters(id)]), [id]);
  const { data, error, loading, reload } = useLoad(fetcher);
  if (loading || error) return (
    <View style={{ flex: 1, backgroundColor: tc(paper) }}>
      <Toolbar compact />
      <Status error={error} onRetry={reload} />
    </View>
  );
  return <StoryPage key={id} detail={data[0]} chapters={data[1]} />;
}

const styles = themed(() => StyleSheet.create({
  line: { width: 37, height: 3, borderRadius: 3, backgroundColor: tc(purple) },
  footer: {
    backgroundColor: tc('#fff'), padding: 12, gap: 9, borderTopLeftRadius: 25, borderTopRightRadius: 25,
    shadowColor: tc('#400039'), shadowOpacity: 0.12, shadowRadius: 12, shadowOffset: { width: 0, height: -3 }, elevation: 12,
  },
}));
