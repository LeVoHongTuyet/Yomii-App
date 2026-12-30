import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router, useFocusEffect, useNavigation } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Categories, Healing, Rank } from '../../components/HomeExtras';
import HomeShelves, { Pick, pickPageSize, suggestions, UpdateRow, useMinute } from '../../components/HomeShelves';
import ShakingBell from '../../components/ShakingBell';
import { useAuth } from '../../hooks/useAuth';
import StoryTypes from '../../components/StoryTypes';
import { getCategories } from '../../data/api';
import { bannerStories } from '../../services/featured';
import { useLoad } from '../../hooks/useLoad';
import {
  ActivityIndicator,
  FlatList,
  Image,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
  useWindowDimensions,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import BookCover, { BookCaption } from '../../components/BookCover';
import ReadingRow, { Cover } from '../../components/ReadingRow';
import { useStories } from '../../hooks/useStories';
import { useHistory } from '../../hooks/useHistory';
import { useTabBarSpace } from '../../components/FloatingTabBar';
import { useTheme, useThemed } from '../../hooks/useTheme';

const purple = '#9000ca';
function openCategory({ id, name }, type = '') {
  router.push({ pathname: '/category/[id]', params: { id, name, type } });
}
const open = (story) => router.push('/story/' + story.id);

function Heading({ title, action, onPress }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  return (
    <View style={[s.row, { minHeight: 48, marginTop: 14, marginBottom: 2 }]}>
      <Text numberOfLines={1} adjustsFontSizeToFit style={{ flexShrink: 1, fontSize: 20, fontWeight: '900', color: tm.fg('#2d0f45') }}>{title}</Text>
      {action ? (
        <Pressable accessibilityRole="button" onPress={onPress} style={{ minHeight: 48, flexDirection: 'row', alignItems: 'center' }}>
          <Text style={{ color: tm.fg(purple), fontWeight: '800', fontSize: 14 }}>{action}</Text>
          <Ionicons name="chevron-forward" size={16} color={tm.fg(purple)} />
        </Pressable>
      ) : null}
    </View>
  );
}

function Featured({ stories, width }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  const [page, setPage] = useState(0);
  const slider = useRef(null);
  const [dragging, setDragging] = useState(false);
  useFocusEffect(
    useCallback(() => {
      if (dragging || stories.length < 2) return;
      const timer = setTimeout(() => {
        const next = (page + 1) % stories.length;
        slider.current?.scrollTo({ x: next * width, animated: true });
        setPage(next);
      }, 5000);
      return () => clearTimeout(timer);
    }, [dragging, page, stories.length, width]),
  );
  return (
    <>
      <ScrollView
        ref={slider}
        onScrollBeginDrag={() => setDragging(true)}
        onScrollEndDrag={() => setDragging(false)}
        horizontal
        pagingEnabled
        showsHorizontalScrollIndicator={false}
        onMomentumScrollEnd={(e) => setPage(Math.round(e.nativeEvent.contentOffset.x / width))}
      >
        {stories.map((story) => (
          <Pressable
            key={story.id}
            accessibilityRole="button"
            onPress={() => open(story)}
            style={{
              width,
              height: Math.max(194, width * 0.51),
              borderRadius: 20,
              overflow: 'hidden',
              backgroundColor: tm.bg('#38165b'),
            }}
          >
            {/* Nền là chính ảnh bìa làm mờ, để mép ảnh liền với khung thay vì nền tím trơn */}
            <Image source={{ uri: story.coverImage }} blurRadius={18} style={StyleSheet.absoluteFill} />
            <View style={[StyleSheet.absoluteFill, { backgroundColor: tm.bg('#2a0d47aa') }]} />
            <Cover story={story} style={{ position: 'absolute', right: 0, width: '68%', height: '100%' }} />
            <LinearGradient
              colors={['#230b3f', '#361350f5', '#34144444', 'transparent'].map(tm.grad)}
              locations={[0, 0.28, 0.72, 1]}
              start={{ x: 0, y: 0 }}
              end={{ x: 1, y: 0 }}
              style={{ flex: 1, padding: 18, justifyContent: 'center', alignItems: 'flex-start', gap: 10 }}
            >
              <Text style={{ color: tm.fg('white'), fontWeight: '800', fontSize: 12 }}>TRUYỆN NỔI BẬT</Text>
              <Text
                numberOfLines={3}
                adjustsFontSizeToFit
                minimumFontScale={0.65}
                style={{ color: tm.fg('white'), fontWeight: '900', fontSize: 28, lineHeight: 32, width: '64%' }}
              >
                {story.title}
              </Text>
              <LinearGradient
                colors={['#bb39e9', '#8200be'].map(tm.grad)}
                start={{ x: 0, y: 0 }}
                end={{ x: 1, y: 1 }}
                style={[s.row, { paddingVertical: 8, paddingHorizontal: 16, borderRadius: 22, gap: 5 }]}
              >
                <Ionicons name="play" size={15} color={tm.fg('white')} />
                <Text style={{ color: tm.fg('white'), fontWeight: '800', fontSize: 15 }}>Đọc ngay</Text>
              </LinearGradient>
            </LinearGradient>
          </Pressable>
        ))}
      </ScrollView>
      <View style={{ flexDirection: 'row', justifyContent: 'center', gap: 10, marginTop: 10 }}>
        {stories.map((story, i) => (
          <View
            key={story.id}
            style={{ width: 8, height: 8, borderRadius: 4, backgroundColor: i === page ? purple : tm.bg('#e5cff7') }}
          />
        ))}
      </View>
    </>
  );
}

export default function Home() {
  const tm = useTheme();
  const s = useThemed(sBase);
  const tabSpace = useTabBarSpace();
  const { data: categories, error: categoriesError, reload } = useLoad(getCategories);
  const soul = categories?.find((c) => c.slug === 'tam-hon');
  const [type, setType] = useState('');
  const [expanded, setExpanded] = useState(false);
  const [section, setSection] = useState('');
  const [refreshing, setRefreshing] = useState(false);
  const latest = section === 'updates';
  const { unread, refreshUnread } = useAuth();
  // Mỗi lần quay lại trang chủ thì hỏi lại số thông báo chưa đọc (vd. vừa nạp xu xong)
  useFocusEffect(
    useCallback(() => {
      refreshUnread();
    }, [refreshUnread]),
  );
  const now = useMinute();
  const navigation = useNavigation();
  const resetHome = useCallback(() => {
    setType('');
    setSection('');
    setExpanded(false);
  }, []);

  useEffect(() => navigation.addListener('tabPress', () => {
    // Chỉ đặt lại khi người dùng bấm lại tab Trang chủ đang mở.
    if (navigation.isFocused()) resetHome();
  }), [navigation, resetHome]);
  const width = Math.min(useWindowDimensions().width, 620) - 24;
  const popular = useStories({ sort: 'views', type, size: pickPageSize });
  const updates = useStories({ sort: 'updated', type });
  const { stories, loading, error, refresh, loadMore } = latest ? updates : popular;
  const { history, hideUnavailable } = useHistory();
  const picks = suggestions(popular.stories, history, updates.stories);
  const recent = history.find((row) => !type || row.type === type);
  const featured = bannerStories(popular.stories);
  const show = (name) => {
    setSection(name);
    setExpanded(!!name);
  };
  const refreshAll = async () => {
    setRefreshing(true);
    reload();
    await Promise.all([popular.refresh(), updates.refresh()]);
    setRefreshing(false);
  };
  const toggleLatest = () => show(latest ? '' : 'updates');
  return (
    <SafeAreaView edges={['top']} style={{ flex: 1, backgroundColor: tm.bg('#fffcf8') }}>
      <FlatList
        key={type + section}
        style={{ width, alignSelf: 'center' }}
        contentContainerStyle={{ paddingBottom: tabSpace }}
        showsVerticalScrollIndicator={false}
        data={section === 'picks' ? picks : expanded ? stories : stories.slice(0, 3)}
        numColumns={latest ? 1 : 3}
        columnWrapperStyle={latest ? undefined : { gap: 8 }}
        keyExtractor={(item) => String(item.id)}
        onRefresh={refreshAll}
        refreshing={refreshing}
        onEndReached={expanded && !error ? loadMore : undefined}
        ListHeaderComponent={
          <>
            <View style={[s.row, { paddingVertical: 6 }]}>
              <Image
                accessibilityLabel="Yomii"
                source={require('../../../assets/yomii.png')}
                resizeMode="contain"
                style={{ width: 70, height: 70 }}
              />
              <View style={s.row}>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel="Tìm truyện"
                  style={s.icon}
                  onPress={() => router.push('/quick-search')}
                >
                  <Ionicons name="search-outline" size={27} />
                </Pressable>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel="Truyện mới cập nhật"
                  accessibilityState={{ selected: latest }}
                  style={s.icon}
                  onPress={toggleLatest}
                >
                  <Ionicons name={latest ? 'flash' : 'flash-outline'} size={26} color={latest ? purple : tm.fg('black')} />
                </Pressable>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={unread ? `Thông báo, ${unread} chưa đọc` : 'Thông báo'}
                  style={s.icon}
                  onPress={() => router.push('/notifications')}
                >
                  <ShakingBell still={!unread} dot={unread > 0} color={tm.fg('black')} />
                </Pressable>
              </View>
            </View>
            <StoryTypes type={type} setType={setType} />
            {error ? (
              <Pressable accessibilityRole="button" onPress={refresh} style={{ minHeight: 48, justifyContent: 'center' }}>
                <Text style={{ color: tm.fg('#ad2031'), padding: 14 }}>{error} Chạm để thử lại.</Text>
              </Pressable>
            ) : null}
            {!section && featured.length > 0 ? (
              <Featured
                key={width + ':' + featured.map((story) => story.id).join(',')}
                width={width}
                stories={featured}
              />
            ) : null}
            {!section ? <Categories categories={categories} error={categoriesError}
              onRetry={reload} onSelect={(item) => openCategory(item, type)} /> : null}
            {stories.length || section ? (
              <>
                {!section ? (
                  <>
                    <Heading
                      title={recent ? 'Đọc tiếp' : 'Gợi ý cho bạn'}
                      action={recent ? 'Xem tất cả' : null}
                      onPress={() => router.push('/library')}
                    />
                    <ReadingRow
                      key={recent?.id ?? 'suggestion'}
                      entry={recent}
                      onUnavailable={hideUnavailable}
                      suggestion={recent ? undefined : (stories[6] ?? stories[0])}
                    />
                  </>
                ) : null}
                <Heading
                  title={latest ? 'Mới cập nhật' : section === 'picks' ? 'Có thể bạn sẽ thích' : 'Thịnh hành'}
                  action={section ? 'Trang chủ' : expanded ? 'Thu gọn' : 'Xem tất cả'}
                  onPress={section ? () => show('') : () => setExpanded(!expanded)}
                />
              </>
            ) : null}
          </>
        }
        renderItem={({ item, index }) => latest ? (
          <UpdateRow item={item} open={open} now={now} />
        ) : section === 'picks' ? (
          <Pick item={item} width={(width - 16) / 3} open={open} />
        ) : (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={item.title}
            onPress={() => open(item)}
            style={{ width: (width - 16) / 3, marginBottom: 14 }}
          >
            <BookCover
              story={item}
              badge={index < 3 ? <Rank index={index} style={{ top: 2, left: -4 }} /> : null}
            />
            <BookCaption title={item.title} meta={item.viewCount + ' lượt xem'} icon="eye-outline" />
          </Pressable>
        )}
        ListEmptyComponent={
          !loading && !error ? (
            <Text style={{ textAlign: 'center', marginTop: 36 }}>Chưa có truyện thuộc loại này.</Text>
          ) : null
        }
        ListFooterComponent={
          // Đang làm mới thì đã có vòng quay phía trên, giữ nguyên nội dung bên dưới
          loading && !refreshing ? (
            <ActivityIndicator color={tm.fg(purple)} />
          ) : !expanded ? (
            <>
              {!!stories.length && <HomeShelves {...{ picks, updates, width, open, show, now }} />}
              <Healing
                actionLabel={soul ? 'Đọc truyện ' + soul.name : 'Khám phá truyện'}
                onPress={soul ? () => openCategory(soul) : () => router.navigate('/search')}
              />
            </>
          ) : null
        }
      />
    </SafeAreaView>
  );
}
const sBase = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  icon: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
});
