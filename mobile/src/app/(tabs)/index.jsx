import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router, useFocusEffect, useNavigation } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Categories, Healing, Rank } from '../../components/HomeExtras';
import StoryTypes from '../../components/StoryTypes';
import { getCategories } from '../../data/api';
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
import ReadingRow, { Cover } from '../../components/ReadingRow';
import { useStories } from '../../hooks/useStories';
import { useHistory } from '../../hooks/useHistory';

const purple = '#9000ca';
function openCategory({ id, name }, type = '') {
  router.push({ pathname: '/category/[id]', params: { id, name, type } });
}
const open = (story) => router.push('/story/' + story.id);

function Heading({ title, action, onPress }) {
  return (
    <View style={[s.row, { marginVertical: 12, paddingHorizontal: 4 }]}>
      <Text style={{ fontSize: 22, fontWeight: '900' }}>{title}</Text>
      {action ? (
        <Pressable hitSlop={8} onPress={onPress}>
          <Text style={{ color: purple, fontWeight: '700' }}>{action}</Text>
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
            onPress={() => open(story)}
            style={{
              width,
              height: Math.max(194, width * 0.51),
              borderRadius: 20,
              overflow: 'hidden',
              backgroundColor: '#38165b',
            }}
          >
            <Cover story={story} style={{ position: 'absolute', right: 0, width: '73%', height: '100%' }} />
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
            style={{ width: 8, height: 8, borderRadius: 4, backgroundColor: i === page ? purple : '#e5cff7' }}
          />
        ))}
      </View>
    </>
  );
}

export default function Home() {
  const { data: categories, reload } = useLoad(getCategories);
  const soul = categories?.find((c) => c.slug === 'tam-hon');
  const [type, setType] = useState('');
  const [expanded, setExpanded] = useState(false);
  const [latest, setLatest] = useState(false);
  const navigation = useNavigation();
  const resetHome = useCallback(() => {
    setType('');
    setLatest(false);
    setExpanded(false);
  }, []);

  useEffect(() => navigation.addListener('tabPress', resetHome), [navigation, resetHome]);
  const width = Math.min(useWindowDimensions().width, 620) - 24;
  const { stories, loading, error, refresh, loadMore } = useStories({
    sort: latest ? 'new' : 'views',
    type,
  });
  const { history, hideUnavailable } = useHistory();
  const recent = history.find((row) => !type || row.type === type);
  const featured = stories.slice(3, 6);
  const toggleLatest = () => {
    setLatest(!latest);
    setExpanded(!latest);
  };
  return (
    <SafeAreaView edges={['top']} style={{ flex: 1, backgroundColor: '#fffcf8' }}>
      <FlatList
        key={type + latest}
        style={{ width, alignSelf: 'center' }}
        contentContainerStyle={{ paddingBottom: 20 }}
        showsVerticalScrollIndicator={false}
        data={expanded ? stories : stories.slice(0, 3)}
        numColumns={3}
        columnWrapperStyle={{ gap: 8 }}
        keyExtractor={(item) => String(item.id)}
        onRefresh={() => {
          refresh();
          reload();
        }}
        refreshing={loading && stories.length === 0}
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
                <Pressable accessibilityLabel="Truyện mới cập nhật" style={s.icon} onPress={toggleLatest}>
                  <Ionicons
                    name={latest ? 'notifications' : 'notifications-outline'}
                    color={latest ? purple : 'black'}
                    size={26}
                  />
                </Pressable>
              </View>
            </View>
            <StoryTypes type={type} setType={setType} />
            {error ? (
              <Pressable onPress={refresh}>
                <Text style={{ color: '#ad2031', padding: 14 }}>{error} Chạm để thử lại.</Text>
              </Pressable>
            ) : null}
            {stories.length ? (
              <>
                {!latest ? (
                  <>
                    <Featured
                      key={width + ':' + stories[0].id}
                      width={width}
                      stories={featured.length ? featured : stories.slice(0, 3)}
                    />
                    <Categories categories={categories} onSelect={(item) => openCategory(item, type)} />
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
                  title={latest ? 'Mới cập nhật' : 'Thịnh hành'}
                  action={latest ? 'Trang chủ' : expanded ? 'Thu gọn' : 'Xem tất cả'}
                  onPress={latest ? toggleLatest : () => setExpanded(!expanded)}
                />
              </>
            ) : null}
          </>
        }
        renderItem={({ item, index }) => (
          <Pressable onPress={() => open(item)} style={{ width: (width - 16) / 3, marginBottom: 16 }}>
            <Cover
              story={item}
              style={{ width: '100%', aspectRatio: 0.82, borderRadius: 12, backgroundColor: '#efe6f6' }}
            />
            {!latest && index < 3 ? <Rank index={index} /> : null}
            <Text numberOfLines={2} style={{ marginTop: 6, fontWeight: '800', fontSize: 15 }}>
              {item.title}
            </Text>
            <Text style={{ color: '#6b626e', fontSize: 12, marginTop: 3 }}>{item.viewCount} lượt xem</Text>
          </Pressable>
        )}
        ListEmptyComponent={
          !loading && !error ? (
            <Text style={{ textAlign: 'center', marginTop: 36 }}>Chưa có truyện thuộc loại này.</Text>
          ) : null
        }
        ListFooterComponent={
          loading ? (
            <ActivityIndicator color={purple} />
          ) : !expanded ? (
            <Healing onPress={soul ? () => openCategory(soul) : undefined} />
          ) : null
        }
      />
    </SafeAreaView>
  );
}
const s = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  icon: { width: 46, height: 46, alignItems: 'center', justifyContent: 'center' },
});
