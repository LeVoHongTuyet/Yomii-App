import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router, useFocusEffect, useNavigation } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Categories, Healing, Rank } from '../../components/HomeExtras';
import HomeShelves, { pickPageSize, suggestions, useMinute } from '../../components/HomeShelves';
import { browseRoute } from '../../services/browse';
import StoryTypes from '../../components/StoryTypes';
import { getBanners, getCategories, getRecommendations } from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import CheckInCard from '../../components/CheckInCard';
import ContinueListening from '../../components/ContinueListening';
import MissionsCard from '../../components/MissionsCard';
import { useLoad } from '../../hooks/useLoad';
import {
  ActivityIndicator,
  FlatList,
  Image,
  Pressable,
  ScrollView,
  StyleSheet,
  View,
  useWindowDimensions,
} from 'react-native';
import Text from '../../components/ThemedText';
import { SafeAreaView } from 'react-native-safe-area-context';
import ReadingRow, { Cover } from '../../components/ReadingRow';
import { useStories } from '../../hooks/useStories';
import { useHistory } from '../../hooks/useHistory';
import { c as tc } from '../../hooks/useTheme';
import { useUnreadNotices } from '../../hooks/useUnreadNotices';
import { badgeText } from '../../services/community';

const purple = '#9000ca';
function openCategory({ id, name }, type = '') {
  router.push({ pathname: '/category/[id]', params: { id, name, type } });
}
const open = (story) => router.push('/story/' + story.id);

function Heading({ title, action, onPress }) {
  return (
    <View style={[s.row, { minHeight: 48, marginVertical: 4, paddingHorizontal: 4 }]}>
      <Text numberOfLines={1} adjustsFontSizeToFit style={{ flexShrink: 1, fontSize: 22, fontWeight: '900' }}>{title}</Text>
      {action ? (
        <Pressable accessibilityRole="button" onPress={onPress} style={{ minHeight: 48, justifyContent: 'center' }}>
          <Text style={{ color: tc(purple), fontWeight: '700' }}>{action}</Text>
        </Pressable>
      ) : null}
    </View>
  );
}

function Featured({ stories, width }) {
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
              backgroundColor: '#38165b',
            }}
          >
            {story.bannerImage ? (
              <Image source={{ uri: story.bannerImage }} accessibilityIgnoresInvertColors resizeMode="cover"
                style={{ position: 'absolute', width: '100%', height: '100%' }} />
            ) : (
              <Cover story={story} style={{ position: 'absolute', right: 0, width: '73%', height: '100%' }} />
            )}
            <LinearGradient
              colors={['#230b3f', '#361350f5', '#34144444', 'transparent']}
              locations={[0, 0.28, 0.72, 1]}
              start={{ x: 0, y: 0 }}
              end={{ x: 1, y: 0 }}
              style={{ flex: 1, padding: 18, justifyContent: 'center', alignItems: 'flex-start', gap: 10 }}
            >
              <Text style={{ color: 'white', fontWeight: '800', fontSize: 12 }}>TRUYỆN NỔI BẬT</Text>
              <Text
                numberOfLines={3}
                adjustsFontSizeToFit
                minimumFontScale={0.65}
                style={{ color: 'white', fontWeight: '900', fontSize: 28, lineHeight: 32, width: '64%' }}
              >
                {story.title}
              </Text>
              <LinearGradient
                colors={['#bb39e9', '#8200be']}
                start={{ x: 0, y: 0 }}
                end={{ x: 1, y: 1 }}
                style={[s.row, { paddingVertical: 8, paddingHorizontal: 16, borderRadius: 22, gap: 5 }]}
              >
                <Ionicons name="play" size={15} color="white" />
                <Text style={{ color: 'white', fontWeight: '800', fontSize: 15 }}>Đọc ngay</Text>
              </LinearGradient>
            </LinearGradient>
          </Pressable>
        ))}
      </ScrollView>
      <View style={{ flexDirection: 'row', justifyContent: 'center', gap: 10, marginTop: 10 }}>
        {stories.map((story, i) => (
          <View
            key={story.id}
            style={{ width: 8, height: 8, borderRadius: 4, backgroundColor: i === page ? tc(purple) : '#e5cff7' }}
          />
        ))}
      </View>
    </>
  );
}

export default function Home() {
  const { data: categories, error: categoriesError, reload } = useLoad(getCategories);
  // Banner admin chọn (GA8); lỗi hoặc trống thì dùng truyện xem nhiều như trước
  const { data: banners, reload: reloadBanners } = useLoad(getBanners);
  const soul = categories?.find((c) => c.slug === 'tam-hon');
  const [type, setType] = useState('');
  const [refreshing, setRefreshing] = useState(false);
  const now = useMinute();
  const navigation = useNavigation();
  const resetHome = useCallback(() => setType(''), []);
  const unread = useUnreadNotices();
  // Gợi ý theo thói quen đọc (chỉ khi đã đăng nhập)
  const { user, optional } = useAuth();
  const uid = user?.id;
  const loadForYou = useCallback(() => (uid ? optional(getRecommendations, 12) : Promise.resolve([])), [uid, optional]);
  const { data: recommended, reload: reloadForYou } = useLoad(loadForYou);

  useEffect(() => navigation.addListener('tabPress', () => {
    // Chỉ đặt lại khi người dùng bấm lại tab Trang chủ đang mở.
    if (navigation.isFocused()) resetHome();
  }), [navigation, resetHome]);
  const width = Math.min(useWindowDimensions().width, 620) - 24;
  const popular = useStories({ sort: 'views', type, size: pickPageSize });
  const updates = useStories({ sort: 'updated', type });
  const { stories, loading, error, refresh } = popular;
  const { history, hideUnavailable } = useHistory();
  const picks = suggestions(popular.stories, history, updates.stories);
  const forYou = uid ? (recommended || []).filter((r) => !type || r.story.type === type) : [];
  const recent = history.find((row) => !type || row.type === type);
  const chosen = (banners || [])
    .filter((b) => b.story && (!type || b.story.type === type))
    .map((b) => ({ ...b.story, bannerImage: b.image }));
  const featured = chosen.length ? chosen : stories.slice(3, 6).length ? stories.slice(3, 6) : stories.slice(0, 3);
  // "Xem tất cả" mở trang riêng nên nút Back quay về đúng Trang chủ.
  const show = (name) => router.push(browseRoute(name, type));
  const refreshAll = async () => {
    setRefreshing(true);
    reload();
    reloadBanners();
    reloadForYou();
    await Promise.all([popular.refresh(), updates.refresh()]);
    setRefreshing(false);
  };
  return (
    <SafeAreaView edges={['top']} style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <FlatList
        key={type}
        style={{ width, alignSelf: 'center' }}
        contentContainerStyle={{ paddingBottom: 20 }}
        showsVerticalScrollIndicator={false}
        data={stories.slice(0, 3)}
        numColumns={3}
        columnWrapperStyle={{ gap: 8 }}
        keyExtractor={(item) => String(item.id)}
        onRefresh={refreshAll}
        refreshing={refreshing}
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
                  <Ionicons name="search-outline" size={27}  color={tc('#000000')}/>
                </Pressable>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel="Truyện mới cập nhật"
                  style={s.icon}
                  onPress={() => show('updates')}
                >
                  <Ionicons name="sparkles-outline" color={tc('#000000')} size={26} />
                </Pressable>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel="Bảng xếp hạng"
                  style={s.icon}
                  onPress={() => router.push('/rankings')}
                >
                  <Ionicons name="trophy-outline" color={tc('#000000')} size={25} />
                </Pressable>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={unread ? `Thông báo, ${unread} tin chưa đọc` : 'Thông báo'}
                  style={s.icon}
                  onPress={() => router.push('/notices')}
                >
                  <Ionicons name="notifications-outline" color={tc('#000000')} size={26} />
                  {!!unread && (
                    <View style={{ position: 'absolute', top: 6, right: 4, minWidth: 18, height: 18, borderRadius: 9, paddingHorizontal: 4,
                      alignItems: 'center', justifyContent: 'center', backgroundColor: '#e0245e', borderWidth: 1.5, borderColor: tc('#fffcf8') }}>
                      <Text style={{ color: '#fff', fontSize: 10, fontWeight: '900' }}>{badgeText(unread)}</Text>
                    </View>
                  )}
                </Pressable>
              </View>
            </View>
            <StoryTypes type={type} setType={setType} />
            <ContinueListening />
            <CheckInCard compact />
            <MissionsCard compact />
            {error ? (
              <Pressable accessibilityRole="button" onPress={refresh} style={{ minHeight: 48, justifyContent: 'center' }}>
                <Text style={{ color: tc('#ad2031'), padding: 14 }}>{error} Chạm để thử lại.</Text>
              </Pressable>
            ) : null}
            {featured.length > 0 ? (
              <Featured
                key={width + ':' + featured.map((story) => story.id).join(',')}
                width={width}
                stories={featured}
              />
            ) : null}
            <Categories categories={categories} error={categoriesError}
              onRetry={reload} onSelect={(item) => openCategory(item, type)} />
            {stories.length ? (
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
                <Heading title="Thịnh hành" action="Xem tất cả" onPress={() => show('popular')} />
              </>
            ) : null}
          </>
        }
        renderItem={({ item, index }) => (
          <Pressable accessibilityRole="button" onPress={() => open(item)} style={{ width: (width - 16) / 3, marginBottom: 16 }}>
            <Cover
              story={item}
              style={{ width: '100%', aspectRatio: 0.82, borderRadius: 12, backgroundColor: tc('#efe6f6') }}
            />
            {index < 3 ? <Rank index={index} /> : null}
            <Text numberOfLines={2} style={{ marginTop: 6, fontWeight: '800', fontSize: 15 }}>
              {item.title}
            </Text>
            <Text style={{ color: tc('#6b626e'), fontSize: 12, marginTop: 3 }}>{item.viewCount} lượt xem</Text>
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
            <ActivityIndicator color={tc(purple)} />
          ) : (
            <>
              {!!stories.length && <HomeShelves {...{ picks, updates, width, open, show, now, forYou }} />}
              <Healing
                actionLabel={soul ? 'Đọc truyện ' + soul.name : 'Khám phá truyện'}
                onPress={soul ? () => openCategory(soul) : () => router.navigate('/search')}
              />
            </>
          )
        }
      />
    </SafeAreaView>
  );
}
const s = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  icon: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
});
