import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router } from 'expo-router';
import { useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  FlatList,
  Image,
  Modal,
  Pressable,
  StyleSheet,
  TextInput,
  View,
  useWindowDimensions,
} from 'react-native';
import Text from '../../components/ThemedText';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Cover } from '../../components/ReadingRow';
import { useAuth } from '../../hooks/useAuth';
import { useLibrary } from '../../hooks/useLibrary';
import { visibleBooks, visitLabel } from '../../services/library';
import { storyTypeName, storyTypes } from '../../services/storyType';
import { c as tc, themed } from '../../hooks/useTheme';

const ink = '#31072e';
const purple = '#9100d3';
const tabs = ['Đang đọc', 'Đã xem', 'Yêu thích', 'Đã đọc'];
const types = ['', 'COMIC', 'NOVEL'];
const filters = ['Tất cả', storyTypes.COMIC, storyTypes.NOVEL];
const empty = ['Bạn chưa có truyện đang đọc.', 'Bạn chưa xem truyện nào.', 'Chưa có truyện yêu thích.', 'Bạn chưa đọc xong truyện nào.'];

function Banner({ viewing, children, name, count, width, search, filter, filtered }) {
  const height = Math.min(115, width * 0.236);
  return (
    <View>
      <View style={[s.row, { gap: 4, paddingLeft: 7, paddingTop: 5 }]}>
        <View style={{ width: 38, height: 30, overflow: 'hidden' }}>
          <Image source={require('../../../assets/yomii.png')} resizeMode="contain"
            style={{ width: 48, height: 48, marginLeft: -5, marginTop: -1 }} />
        </View>
        <Text style={{ color: tc(purple), fontWeight: '900', fontSize: 24 }}>Yomii</Text>
      </View>
      <View style={[s.row, { width: viewing ? '100%' : '72%', paddingLeft: 8, marginVertical: 5 }]}>
        <Text adjustsFontSizeToFit numberOfLines={1} style={{ flex: 1, fontSize: 28, fontWeight: '900', color: tc(ink) }}>Tủ truyện</Text>
        <Pressable accessibilityRole="button" accessibilityLabel="Tìm trong tủ truyện" onPress={search} style={s.icon}>
          <Ionicons name="search-outline" size={24} color={tc(ink)} />
        </Pressable>
        <Pressable accessibilityRole="button" accessibilityLabel="Lọc loại truyện" onPress={filter} style={s.icon}>
          <Ionicons name="options-outline" size={25} color={filtered ? tc(purple) : tc(ink)} />
        </Pressable>
      </View>
      {viewing && children}
      {viewing ? <VisitBanner width={width} /> : <View>
      <LinearGradient colors={[tc('#f8ebff'), tc('#eed0ff'), tc('#f8eaff')]} start={{ x: 0, y: 0 }} end={{ x: 0.8, y: 1 }}
        style={{ height, borderRadius: 19, overflow: 'hidden', paddingLeft: 18, justifyContent: 'center' }}>
        {[-19, 16, width * 0.49, width * 0.57].map((left, i) => (
          <View key={i} style={[s.cloud, { left, bottom: i === 0 || i === 3 ? -33 : -46 }]} />
        ))}
        <View style={{ width: '64%', gap: 4 }}>
          <View style={[s.row, { gap: 7 }]}>
            <Text numberOfLines={1} adjustsFontSizeToFit minimumFontScale={0.68}
              style={{ color: tc(ink), fontSize: 23, fontWeight: '900', flexShrink: 1 }}>
              {name ? 'Chào ' + name + '!' : 'Chào bạn!'}
            </Text>
            <Ionicons name="star-outline" size={21} color={tc(purple)} />
          </View>
          <Text numberOfLines={1} adjustsFontSizeToFit style={{ color: tc('#540d54'), fontSize: 16 }}>
            Bạn đang đọc <Text style={{ fontWeight: '900' }}>{count ?? '–'}</Text> truyện
          </Text>
        </View>
      </LinearGradient>
      <View pointerEvents="none" style={{ position: 'absolute', right: 0, bottom: 0, width: '39%',
        height: height + 66, overflow: 'hidden', borderBottomRightRadius: 19 }}>
        <Image source={require('../../../assets/library-mascot.png')} resizeMode="contain"
          style={{ position: 'absolute', right: -6, bottom: -10, width: '100%', height: '105%' }} />
        <Ionicons name="star" color={tc('#ba6ae0')} size={14} style={{ position: 'absolute', top: '41%', right: 7 }} />
      </View>
      </View>}
      {!viewing && children}
    </View>
  );
}

function VisitBanner({ width }) {
  const height = Math.min(155, Math.max(112, width * 0.34));
  return (
    <View style={{ marginTop: 26, marginBottom: 6 }}>
      <LinearGradient colors={[tc('#faefff'), tc('#f2ddff'), tc('#ebcaff')]}
        style={{ height, borderRadius: 18, overflow: 'hidden', justifyContent: 'center', paddingLeft: 14 }}>
        {[-22, 12, width * 0.48].map(left => <View key={left} style={[s.cloud, { left, bottom: -40 }]} />)}
        <Text adjustsFontSizeToFit numberOfLines={1} style={{ width: '60%', fontSize: 21, fontWeight: '900', color: tc(ink) }}>
          Dấu chân của bạn <Text style={{ color: tc(purple) }}>☆</Text>
        </Text>
        <Text style={{ width: '58%', color: tc(ink), fontSize: 14, marginTop: 5 }}>Những câu chuyện bạn từng ghé qua.</Text>
        {[0, 1, 2].map(i => <Ionicons key={i} name="paw" color={tc('#be77ed')} size={12}
          style={{ position: 'absolute', bottom: 10 + i * 9, right: width * 0.38 + (2 - i) * 17 }} />)}
      </LinearGradient>
      <Image source={require('../../../assets/library-mascot.png')} resizeMode="contain"
        style={{ position: 'absolute', right: 3, bottom: -5, width: '38%', height: height + 17 }} />
    </View>
  );
}

function VisitRow({ item, first, heading, clear }) {
  const chapter = item.chapterIds[0];
  return (
    <View>
      {!!heading && <View style={[s.listRow, { marginTop: 6 }]}>
        <Text style={{ flex: 1, color: tc(ink), fontWeight: '900', fontSize: 18 }}>{heading}</Text>
        {first && <Pressable accessibilityRole="button" onPress={clear} style={{ minHeight: 48, justifyContent: 'center' }}>
          <Text style={{ color: tc(purple), fontWeight: '700' }}>Xóa lịch sử</Text>
        </Pressable>}
      </View>}
      <View style={[s.listRow, { gap: 6, paddingVertical: 7 }]}>
        <Pressable accessibilityRole="button" style={[s.row, { flex: 1, gap: 10 }]} onPress={() => router.push('/story/' + item.id)}>
          <Cover story={item} style={[s.cover, { width: '39%', aspectRatio: 1.52 }]} />
          <View style={{ flex: 1, gap: 3 }}>
            <Text numberOfLines={2} style={{ color: tc(ink), fontWeight: '900', fontSize: 16 }}>{item.title}</Text>
            <Text numberOfLines={1} style={{ color: tc(ink) }}>{item.genre || storyTypeName(item.type)}</Text>
            <Text style={{ color: tc('#906795'), fontSize: 12 }}><Ionicons name="eye" size={14}  color={tc('#000000')}/>  {item.time}</Text>
          </View>
        </Pressable>
        {chapter != null && <Pressable accessibilityRole="button" style={[s.sort, { borderColor: tc(purple), backgroundColor: 'transparent', justifyContent: 'center' }]}
          onPress={() => router.push({ pathname: '/chapter/[id]', params: { id: chapter, type: item.type } })}>
          <Text style={{ color: tc(purple), fontWeight: '700', fontSize: 13 }}>Đọc ngay</Text>
        </Pressable>}
      </View>
    </View>
  );
}

function Book({ item, grid, width }) {
  const { entry, progress, position, total } = item;
  function open() {
    if (entry && progress < 100) {
      router.push({ pathname: '/chapter/[id]', params: { id: entry.id, type: item.type } });
    } else router.push('/story/' + item.id);
  }
  return (
    <Pressable accessibilityRole="button" onPress={open}
      style={grid ? { width: (width - 18) / 3, marginBottom: 16 } : s.listRow}>
      <Cover story={item} style={[s.cover, grid ? { width: '100%', aspectRatio: 1.14 } : { width: 92, height: 83 }]} />
      <View style={{ flex: 1, paddingHorizontal: 2, gap: 4, paddingTop: grid ? 5 : 0 }}>
        <Text numberOfLines={grid ? 1 : 2} style={{ fontWeight: '800', fontSize: grid ? 15 : 17, color: tc(ink) }}>{item.title}</Text>
        {!grid && !!item.authorName && <Text numberOfLines={1} style={s.meta}>{item.authorName}</Text>}
        <Text numberOfLines={1} adjustsFontSizeToFit style={s.meta}>
          {entry ? (grid ? `Ch. ${entry.number} · ${position}/${total}` : `Chương ${entry.number} · ${position}/${total} chương · ${progress}%`)
            : progress == null ? 'Chưa đọc' : 'Chọn lại chương'}
        </Text>
        <View accessibilityLabel={'Đã đọc ' + (progress || 0) + '% cả truyện'} style={s.track}>
          <LinearGradient colors={[tc('#b000f6'), tc('#8200db')]} start={{ x: 0, y: 0 }} end={{ x: 1, y: 0 }}
            style={{ width: (progress || 0) + '%', height: '100%', borderRadius: 6 }} />
        </View>
      </View>
      {!grid && <Ionicons name="chevron-forward" size={19} color={tc('#956b91')} />}
    </Pressable>
  );
}

export default function Library() {
  const { user } = useAuth();
  const { shelves, loading, error, favoriteError, clearViewed, refresh } = useLibrary();
  const [tab, setTab] = useState(0);
  const [gridMode, setGrid] = useState(true);
  const viewing = tab === 1;
  const grid = gridMode && !viewing;
  const [sort, setSort] = useState(0);
  const [type, setType] = useState(0);
  const [menu, setMenu] = useState('');
  const [search, setSearch] = useState(false);
  const [query, setQuery] = useState('');
  const width = Math.min(useWindowDimensions().width - 30, 600);
  const name = [user?.lastName, user?.firstName].filter(Boolean).join(' ') || user?.username;
  const orders = [tab === 2 ? 'Yêu thích gần đây' : 'Đọc gần đây', 'Tên A–Z', 'Tiến độ cao'];
  const failure = error || (tab === 2 && favoriteError);
  const guest = tab === 2 && !user;
  const visible = visibleBooks(shelves?.[tab] || [], query, types[type], viewing ? 0 : sort);
  const now = new Date();
  const items = viewing ? visible.map(item => ({ ...item, ...visitLabel(item.viewedAt, now) })) : visible;
  function confirmClear() {
    Alert.alert('Xóa lịch sử xem?', user
      ? 'Xóa mục Đã xem của tài khoản trên các thiết bị.'
      : 'Xóa tất cả truyện trong mục Đã xem trên thiết bị này.', [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: () => clearViewed().catch(() => Alert.alert('Không thể xóa lịch sử xem.')) },
    ]);
  }
  function toggleSearch() {
    setQuery('');
    setSearch(!search);
  }
  return (
    <SafeAreaView edges={['top']} style={{ flex: 1, backgroundColor: tc('#fffbfa'), alignItems: 'center' }}>
      <FlatList key={grid ? 'grid' : 'list'} style={{ width }} data={items}
        numColumns={grid ? 3 : 1} columnWrapperStyle={grid ? { gap: 9 } : undefined}
        keyboardShouldPersistTaps="handled" keyboardDismissMode="on-drag" showsVerticalScrollIndicator={false}
        refreshing={loading && !!shelves} onRefresh={refresh} keyExtractor={item => String(item.id)}
        renderItem={({ item, index }) => viewing ?
          <VisitRow item={item} first={index === 0} clear={confirmClear}
            heading={items[index - 1]?.day !== item.day && item.day} /> : <Book {...{ item, grid, width }} />}
        ListHeaderComponent={
          <>
            <Banner {...{ name, width }} count={shelves?.[0].length} search={toggleSearch}
              filter={() => setMenu('type')} filtered={type !== 0} viewing={viewing}>
              <View style={[s.row, { borderBottomColor: tc('#e7d6e6'), borderBottomWidth: 1 }]}>
                {tabs.map((title, i) => (
                  <Pressable key={title} accessibilityRole="tab" accessibilityState={{ selected: tab === i }}
                    onPress={() => setTab(i)} style={{ flex: 1, alignItems: 'center', justifyContent: 'center', minHeight: 48 }}>
                    <Text adjustsFontSizeToFit numberOfLines={1} style={{ fontSize: 15, fontWeight: '800', color: tab === i ? tc(purple) : tc(ink) }}>{title}</Text>
                    {tab === i && <View style={s.underline} />}
                  </Pressable>
                ))}
              </View>
              </Banner>
            {search && <View style={[s.row, s.search]}>
              <Ionicons name="search-outline" size={19} color={tc(purple)} />
              <TextInput autoFocus value={query} onChangeText={setQuery} style={{ flex: 1, color: tc(ink), paddingVertical: 10 }}
                placeholder="Tìm tên truyện, tác giả" placeholderTextColor={tc('#896e87')} />
              <Pressable accessibilityRole="button" onPress={toggleSearch} accessibilityLabel="Đóng tìm kiếm" style={[s.icon, { marginRight: -12 }]}>
                <Ionicons name="close-circle" size={21} color={tc(purple)} />
              </Pressable>
            </View>}
            {!viewing && <View style={[s.row, { justifyContent: 'space-between', marginVertical: 8 }]}>
              <Pressable accessibilityRole="button" style={[s.row, s.sort]} onPress={() => setMenu('sort')}>
                <Text numberOfLines={1} style={{ flexShrink: 1, color: tc(ink), fontSize: 14, fontWeight: '700' }}>{orders[sort]}</Text>
                <Ionicons name="chevron-down" size={17} color={tc(ink)} />
              </Pressable>
              <View style={[s.row, s.switcher]}>
                {['grid', 'list'].map((icon, i) => (
                  <Pressable key={icon} accessibilityRole="button" accessibilityLabel={i ? 'Dạng danh sách' : 'Dạng lưới'}
                    accessibilityState={{ selected: grid === !i }} onPress={() => setGrid(!i)}
                    style={[s.mode, grid === !i && { backgroundColor: tc('#f3deff') }]}>
                    <Ionicons name={icon} size={18} color={grid === !i ? tc(purple) : tc(ink)} />
                  </Pressable>
                ))}
              </View>
            </View>}
            {type !== 0 && <Pressable accessibilityRole="button" onPress={() => setType(0)}
              accessibilityLabel={'Bỏ lọc ' + filters[type]} style={{ alignSelf: 'flex-start', minHeight: 48, justifyContent: 'center' }}>
              <Text style={{ color: tc(purple) }}>{filters[type]}  ×</Text>
            </Pressable>}
          </>
        }
        ListEmptyComponent={loading ? <ActivityIndicator color={tc(purple)} /> : (
          <View style={{ alignItems: 'center', paddingVertical: 36, paddingHorizontal: 15, gap: 14 }}>
            <Ionicons name={viewing ? 'eye-outline' : tab === 2 ? 'heart-outline' : 'book-outline'} size={36} color={tc('#b688ce')} />
            <Text style={{ color: tc(ink), textAlign: 'center', fontSize: 16 }}>
              {failure || (guest ? 'Đăng nhập để xem truyện yêu thích.' :
                query || type ? 'Không tìm thấy truyện phù hợp.' : empty[tab])}
            </Text>
            <Pressable accessibilityRole="button" style={{ minHeight: 48, justifyContent: 'center' }} onPress={() => {
              if (failure) refresh();
              else if (guest) router.push('/login');
              else if (query || type) { setQuery(''); setType(0); }
              else router.push('/search');
            }}>
              <Text style={{ color: tc(purple), fontWeight: '700' }}>
                {failure ? 'Thử lại' : guest ? 'Đăng nhập' : query || type ? 'Xóa bộ lọc' : 'Khám phá truyện'}
              </Text>
            </Pressable>
          </View>
        )} />
      <Modal transparent visible={!!menu} animationType="fade" onRequestClose={() => setMenu('')}>
        <View style={{ flex: 1, justifyContent: 'flex-end', backgroundColor: tc('#21002155') }}>
          <Pressable accessibilityRole="button" style={{ flex: 1 }} onPress={() => setMenu('')} accessibilityLabel="Đóng" />
          <View style={s.sheet}>
            <Text style={{ color: tc(ink), fontSize: 20, fontWeight: '900', marginBottom: 12 }}>
              {menu === 'type' ? 'Lọc loại truyện' : 'Sắp xếp theo'}
            </Text>
            {(menu === 'type' ? filters : orders).map((label, i) => (
              <Pressable key={label} accessibilityRole="button" accessibilityState={{ selected: i === (menu === 'type' ? type : sort) }}
                style={[s.row, { justifyContent: 'space-between', height: 50 }]}
                onPress={() => { (menu === 'type' ? setType : setSort)(i); setMenu(''); }}>
                <Text style={{ color: tc(ink), fontSize: 16 }}>{label}</Text>
                {i === (menu === 'type' ? type : sort) && <Ionicons name="checkmark" size={22} color={tc(purple)} />}
              </Pressable>
            ))}
          </View>
        </View>
      </Modal>
    </SafeAreaView>
  );
}

const s = themed(() => StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  icon: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  cloud: { position: 'absolute', width: 66, height: 66, borderRadius: 33, backgroundColor: tc('#ffffff60') },
  search: { backgroundColor: tc('#f5eaf9'), borderRadius: 18, marginTop: 12, paddingHorizontal: 12, gap: 7 },
  underline: { position: 'absolute', bottom: -1, width: '78%', borderRadius: 3, height: 4, backgroundColor: tc(purple) },
  sort: { borderRadius: 16, borderColor: tc('#d8a3fd'), borderWidth: 1, backgroundColor: tc('#fbf2ff'),
    paddingHorizontal: 12, minHeight: 48, gap: 9, maxWidth: '68%' },
  switcher: { borderRadius: 10, overflow: 'hidden', borderWidth: 1, borderColor: tc('#dfc8df') },
  mode: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center', borderRadius: 9 },
  listRow: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 10,
    borderBottomWidth: 1, borderBottomColor: tc('#f1e3ef') },
  cover: { backgroundColor: tc('#f4e8ff'), borderRadius: 11 },
  meta: { color: tc('#5c205f'), fontSize: 13 },
  track: { borderRadius: 6, backgroundColor: tc('#e6bfff'), height: 5, marginTop: 2, overflow: 'hidden' },
  sheet: { backgroundColor: tc('#fffafd'), borderTopLeftRadius: 24, borderTopRightRadius: 24, padding: 24, paddingBottom: 38 },
}));
