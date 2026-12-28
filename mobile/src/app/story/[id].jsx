import { Ionicons } from '@expo/vector-icons';
import { LinearGradient } from 'expo-linear-gradient';
import { router, Stack, useFocusEffect, useLocalSearchParams } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Alert, Animated, Image, Pressable, Share, StyleSheet, TextInput, View, useWindowDimensions } from 'react-native';
import Text from '../../components/ThemedText';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import Status from '../../components/Status';
import { Details, Showcase, ink, paper, purple } from '../../components/StoryShowcase';
import { getChapters, getStory, storyShareUrl } from '../../data/api';
import ReportSheet from '../../components/ReportSheet';
import BundleUnlock from '../../components/BundleUnlock';
import ReadingListSheet from '../../components/ReadingListSheet';
import SupportCard from '../../components/SupportCard';
import RecapCard from '../../components/RecapCard';
import { downloadChapters, useDownloadIndex } from '../../hooks/useDownloads';
import { isDownloaded } from '../../services/downloads';
import { freeAtText } from '../../services/wallet';
import { useAuth } from '../../hooks/useAuth';
import { useHistory, useHistoryKey, rememberVisit, syncLibrary } from '../../hooks/useHistory';
import { loadMarked, syncBookmarks } from '../../hooks/useNarration';
import { useReadChapters } from '../../hooks/useReadChapters';
import { findChapters } from '../../services/readChapters';
import { useLoad } from '../../hooks/useLoad';
import { c as tc, themed } from '../../hooks/useTheme';

const row = { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 6 };
const hit = { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' };

function Toolbar({ story, compact, download }) {
  const { top } = useSafeAreaInsets();
  const [reporting, setReporting] = useState(null);
  const [listing, setListing] = useState(false);
  const closeLists = useCallback(() => setListing(false), []);
  const color = compact ? tc(ink) : tc('#fff');
  const back = () => router.canGoBack() ? router.back() : router.replace('/');
  const share = () => Share.share({
    message: [story.title, story.authorName, storyShareUrl(story.id)].filter(Boolean).join('\n'),
  }).catch(e => Alert.alert('Không thể chia sẻ', e.message));
  return (
    <View style={[row, { paddingTop: top, paddingHorizontal: 6, backgroundColor: compact ? tc(paper) : 'transparent' }]}>
      <Pressable accessibilityRole="button" accessibilityLabel="Quay lại" style={hit} onPress={back}>
        <Ionicons name="arrow-back" size={26} color={color} />
      </Pressable>
      <Text numberOfLines={1} style={{ flex: 1, fontSize: compact ? 17 : 24, fontWeight: '900', color, textAlign: compact ? 'left' : 'center' }}>
        {compact ? story?.title || 'Chi tiết truyện' : 'Yomii'}
      </Text>
      {story && download && <Pressable accessibilityRole="button" accessibilityLabel={download.label} style={hit}
        disabled={download.busy} onPress={download.onPress}>
        <Ionicons name={download.icon} size={24} color={color} style={{ opacity: download.busy ? 0.5 : 1 }} />
      </Pressable>}
      {story && <Pressable accessibilityRole="button" accessibilityLabel="Thêm vào danh sách đọc" style={hit}
        onPress={() => setListing(true)}>
        <Ionicons name="albums-outline" size={23} color={color} />
      </Pressable>}
      {story && <Pressable accessibilityRole="button" accessibilityLabel="Báo cáo truyện" style={hit}
        onPress={() => setReporting({ type: 'STORY', id: story.id, label: story.title })}>
        <Ionicons name="flag-outline" size={22} color={color} />
      </Pressable>}
      {story && <Pressable accessibilityRole="button" accessibilityLabel="Chia sẻ truyện" style={hit} onPress={share}>
        <Ionicons name="arrow-redo" size={24} color={color} />
      </Pressable>}
      {story && <ReportSheet target={reporting} onClose={() => setReporting(null)} />}
      {story && <ReadingListSheet storyId={story.id} visible={listing} onClose={closeLists} />}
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

function StoryPage({ detail, chapters, onRefresh }) {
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
  const { user, exchangeLibrary, authed } = useAuth();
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
    const show = () => loadMarked(readerId, story.id).then(ids => { if (live) setMarked(ids); }).catch(console.warn);
    // GM17: hiện bản trên máy ngay, đồng bộ xong thì hiện lại
    show().then(() => user && syncBookmarks(readerId, authed)).then(() => user && show());
    return () => { live = false; };
  }, [readerId, story.id, user, authed]));
  const read = useReadChapters(historyKey, story.id);
  // GM6: tải các chương về máy để đọc offline
  const [downloads, reloadDownloads] = useDownloadIndex();
  const [progress, setProgress] = useState(null);
  // Chương đọc sớm còn khóa không tải được (server không trả nội dung)
  const loadable = chapters.filter(c => !c.locked);
  const missingIds = loadable.filter(c => !isDownloaded(downloads, story.id, c.id)).map(c => c.id);
  const allSaved = loadable.length > 0 && missingIds.length === 0;
  const busyDownload = !!progress && !progress.done;
  function startDownload() {
    const lockedCount = chapters.length - loadable.length;
    Alert.alert('Tải truyện để đọc offline?', `Tải ${missingIds.length} chương còn thiếu của "${story.title}" vào máy.`
      + (lockedCount ? ` ${lockedCount} chương đọc sớm chưa mở khóa sẽ được bỏ qua.` : '')
      + (story.type === 'COMIC' ? ' Truyện tranh có nhiều ảnh, nên dùng Wi-Fi.' : ''), [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Tải về', onPress: async () => {
        try {
          await downloadChapters(story, loadable.map(c => c.id), (done, total) =>
            setProgress({ text: `Đang tải ${done}/${total} chương…`, icon: 'cloud-download-outline' }));
          setProgress({ text: 'Đã tải xong, đọc được khi không có mạng', icon: 'cloud-done-outline', done: true });
        } catch (e) {
          setProgress(null);
          Alert.alert('Tải chưa xong', 'Các chương đã tải vẫn được giữ. Thử lại khi mạng ổn định.');
          console.warn('Tải offline lỗi', e);
        } finally {
          reloadDownloads();
        }
      } },
    ]);
  }
  useEffect(() => {
    if (!progress?.done) return undefined;
    const timer = setTimeout(() => setProgress(null), 2500);
    return () => clearTimeout(timer);
  }, [progress]);
  const download = !loadable.length ? null : allSaved
    ? { icon: 'cloud-done-outline', label: 'Đã tải hết chương, xem trong Truyện đã tải', onPress: () => router.push('/downloads') }
    : { icon: 'cloud-download-outline', label: 'Tải truyện để đọc offline', onPress: startDownload, busy: busyDownload };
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
  const lockedCount = chapters.filter(c => c.locked).length;
  const chapterRows = !chapters.length ? ['empty']
    : [...(lockedCount >= 2 ? ['bundle'] : []), ...(searchable ? ['search'] : []), ...(found.length ? found : ['none'])];
  // AI1: đã đọc dở truyện chữ thì có thẻ tóm tắt phần đã đọc
  const recap = !!user && story.type === 'NOVEL' && !!current;
  const rows = ['header', 'tabs', ...(showChapters ? chapterRows : [...(recap ? ['recap'] : []), 'support', 'details'])];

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
    if (item === 'support') return <SupportCard storyId={story.id} title={story.title} />;
    if (item === 'recap') return <RecapCard key={current.id} chapter={current} readAt={saved?.readAt} />;
    if (item === 'bundle') return <BundleUnlock storyId={story.id} lockedCount={lockedCount} onUnlocked={onRefresh} />;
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
        accessibilityLabel={`Chương ${item.number}${item.title ? ': ' + item.title : ''}${item.locked ? `, đọc sớm ${item.price} xu, miễn phí lúc ${freeAtText(item.freeAt)}` : ''}${selected ? ', đang đọc' : done ? ', đã đọc' : ''}${flagged ? ', đã đánh dấu' : ''}`} style={[row, { padding: 17, gap: 10, backgroundColor: selected ? tc('#f6eaff') : tc(paper), borderBottomWidth: 1, borderColor: tc('#f1e2eb') }]}>
        <Ionicons name={selected ? 'book' : done ? 'checkmark-circle' : 'book-outline'} size={20} color={done && !selected ? tc('#2e9d6a') : tc(purple)} />
        <Text style={{ flex: 1, color: selected ? tc(purple) : done ? tc('#8a6d86') : tc(ink), lineHeight: 22, fontSize: 16, fontWeight: '600' }}>
          Chương {item.number}{item.title ? ': ' + item.title : ''}
        </Text>
        {flagged && <Ionicons name="bookmark" size={19} color={tc('#e0436e')} />}
        {item.locked && <View style={[row, { gap: 4, paddingHorizontal: 9, paddingVertical: 4, borderRadius: 12, backgroundColor: tc('#fff1d6') }]}>
          <Ionicons name="lock-closed" size={13} color={tc('#9a5b00')} />
          <Text style={{ color: tc('#9a5b00'), fontWeight: '800', fontSize: 13 }}>{item.price} xu</Text>
        </View>}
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
      <Toolbar story={story} compact={compact} download={download} />
      {!!progress && <View pointerEvents="none" accessibilityLiveRegion="polite"
        style={{ position: 'absolute', left: 0, right: 0, bottom: Math.max(12, bottom) + 84, alignItems: 'center' }}>
        <View style={[row, { paddingHorizontal: 18, paddingVertical: 10, borderRadius: 22, backgroundColor: tc(ink), elevation: 4 }]}>
          <Ionicons name={progress.icon} size={18} color={tc(paper)} />
          <Text style={{ color: tc(paper), fontWeight: '700' }}>{progress.text}</Text>
        </View>
      </View>}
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
  // TT3: chương đọc sớm khóa hay mở tùy người đọc; tải lại danh sách (không chớp màn hình)
  // khi đăng nhập/đăng xuất hoặc quay về từ màn đọc sau khi mở khóa
  const { user } = useAuth();
  const viewer = user?.username ?? null;
  const [fresh, setFresh] = useState(null);
  useFocusEffect(useCallback(() => {
    if (!data) return undefined;
    let live = true;
    getChapters(id).then(list => { if (live) setFresh({ id, viewer, list }); }).catch(() => {});
    return () => { live = false; };
  }, [data, id, viewer]));
  const refresh = useCallback(() => {
    getChapters(id).then(list => setFresh({ id, viewer, list })).catch(() => {});
  }, [id, viewer]);
  if (loading || error) return (
    <View style={{ flex: 1, backgroundColor: tc(paper) }}>
      <Toolbar compact />
      <Status error={error} onRetry={reload} />
    </View>
  );
  const chapters = fresh?.id === id && fresh.viewer === viewer ? fresh.list : data[1];
  return <StoryPage key={id} detail={data[0]} chapters={chapters} onRefresh={refresh} />;
}

const styles = themed(() => StyleSheet.create({
  line: { width: 37, height: 3, borderRadius: 3, backgroundColor: tc(purple) },
  footer: {
    backgroundColor: tc('#fff'), padding: 12, gap: 9, borderTopLeftRadius: 25, borderTopRightRadius: 25,
    shadowColor: tc('#400039'), shadowOpacity: 0.12, shadowRadius: 12, shadowOffset: { width: 0, height: -3 }, elevation: 12,
  },
}));
