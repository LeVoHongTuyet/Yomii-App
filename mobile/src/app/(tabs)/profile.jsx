import Ionicons from '@expo/vector-icons/Ionicons';
import { router, useIsFocused } from 'expo-router';
import { LinearGradient } from 'expo-linear-gradient';
import { useCallback, useState } from 'react';
import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';
import {
  ActivityIndicator,
  Alert,
  Image,
  Pressable,
  ScrollView,
  StyleSheet,
  View,
  useWindowDimensions,
} from 'react-native';
import Text from '../../components/ThemedText';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useAuth } from '../../hooks/useAuth';
import { useHistory } from '../../hooks/useHistory';
import { useLoad } from '../../hooks/useLoad';
import { formatDuration, useReadingStats } from '../../hooks/useReadingStats';
import { getLibraryBooks } from '../../data/api';
import { buildShelves } from '../../services/library';
import { formatCoins } from '../../services/wallet';
import Status from '../../components/Status';
import AchievementsCard from '../../components/AchievementsCard';
import { useThemePicker } from '../../hooks/useThemePicker';
import { c as tc, themed } from '../../hooks/useTheme';

const cream = '#fbf7f3';
const deep = '#2b0f45';
const shortcuts = themed(() => [
  ['time-outline', 'Lịch sử', tc('#efe6fb'), tc('#5b1fb0'), '/library'],
  ['heart-outline', 'Yêu thích', tc('#fde8ee'), tc('#e0436e'), '/activity?section=favorites'],
  ['chatbubble-ellipses-outline', 'Bình luận', tc('#e1eefc'), tc('#1f5fae'), '/activity?section=comments'],
  ['bookmark-outline', 'Dấu trang', tc('#fff1d9'), tc('#b5650d'), '/bookmarks'],
  ['cloud-download-outline', 'Đã tải', tc('#ddf7ee'), tc('#13805f'), '/downloads'],
  ['albums-outline', 'Danh sách', tc('#f3e8ff'), tc('#8200d9'), '/reading-lists'],
  ['create-outline', 'Viết truyện', tc('#fdeedc'), tc('#c2410c'), '/writer'],
  ['ribbon-outline', 'Cuộc thi', tc('#fff1d9'), tc('#b5650d'), '/contests'],
]);

function WeekCard({ week, weekSeconds, streak }) {
  const max = Math.max(...week.map((d) => d.seconds), 1);
  return (
    <View style={p.week}>
      <View style={[s.row, { alignItems: 'flex-start' }]}>
        <View style={{ gap: 2 }}>
          <Text style={{ color: '#f1e6ff', fontSize: 17, fontWeight: '600' }}>Tuần này</Text>
          <Text style={{ color: 'white', fontSize: 28, fontWeight: '900' }}>{formatDuration(weekSeconds)}</Text>
        </View>
        <View style={[s.row, { gap: 6, marginTop: 4 }]}>
          <Ionicons name="flame" size={20} color={streak ? '#ffa15c' : '#a98cc4'} />
          <Text style={{ color: 'white', fontSize: 15, fontWeight: '600' }}>
            {streak ? `${streak} ngày liên tiếp` : 'Đọc để bắt đầu chuỗi'}
          </Text>
        </View>
      </View>
      <View style={{ flexDirection: 'row', alignItems: 'flex-end', gap: 10, marginTop: 16, height: 150 }}>
        {week.map((day) => (
          <View key={day.label} style={{ flex: 1, alignItems: 'center', gap: 8 }}>
            <View
              style={{
                width: '100%',
                height: 14 + (day.seconds / max) * 100,
                borderRadius: 10,
                backgroundColor: day.today ? '#ffb08a' : day.seconds ? '#d2b8f5' : '#e6d9fa',
              }}
            />
            <Text style={{ color: 'white', fontSize: 14, fontWeight: day.today ? '800' : '500' }}>
              {day.label}
            </Text>
          </View>
        ))}
      </View>
    </View>
  );
}

export default function Profile() {
  const theme = useThemePicker('/profile');
  const { user, ready, sessionError, retrySession, getActivity, setProfileImage, getWallet } = useAuth();
  const focused = useIsFocused();
  const { history } = useHistory();
  const reading = useReadingStats();
  // Tab vẫn được giữ trong bộ nhớ. Tải lại hoạt động khi quay về tab.
  const activity = useLoad(getActivity, { enabled: focused && !!user });
  const wallet = useLoad(getWallet, { enabled: focused && !!user });
  const { top } = useSafeAreaInsets();
  const { width } = useWindowDimensions();
  const [busy, setBusy] = useState(null);
  const recent = useLoad(
    useCallback(async () => {
      if (!user) return null;
      const books = await getLibraryBooks(history.map((entry) => entry.storyId));
      const [reading, , finished] = buildShelves(books, history, []);
      return { reading: reading.length, finished: finished.length };
    }, [user, history]),
  );
  if (!ready) return <Status error={sessionError} onRetry={retrySession} />;
  if (!user) return <Guest />;

  const name = [user.lastName, user.firstName].filter(Boolean).join(' ') || user.username;
  const stats = [
    ['Đã đọc', recent.data?.finished ?? '–'],
    ['Yêu thích', activity.data?.favorites.length ?? '–'],
    ['Đang đọc', recent.data?.reading ?? '–'],
  ];
  const coverHeight = top + 250;
  const avatar = 136;

  async function pick(kind) {
    const result = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ['images'],
      allowsEditing: true,
      aspect: kind === 'avatar' ? [1, 1] : [16, 10],
      quality: 1,
    });
    if (result.canceled) return;
    save(kind, result.assets[0]);
  }

  async function save(kind, image) {
    setBusy(kind);
    try {
      // Ảnh từ điện thoại thường vài MB: thu nhỏ và nén JPEG để không vượt giới hạn 5 MB của server
      if (image) {
        const width = kind === 'avatar' ? 512 : 1440;
        const context = ImageManipulator.manipulate(image.uri);
        if (image.width > width) context.resize({ width });
        const rendered = await context.renderAsync();
        const small = await rendered.saveAsync({ compress: 0.8, format: SaveFormat.JPEG });
        image = { uri: small.uri, mimeType: 'image/jpeg', fileName: kind + '.jpg' };
      }
      await setProfileImage(kind, image);
    } catch (e) {
      Alert.alert(image ? 'Không tải được ảnh' : 'Không gỡ được ảnh', e.message);
    } finally {
      setBusy(null);
    }
  }

  // Chưa có ảnh thì mở thư viện luôn, có rồi thì hỏi đổi hay gỡ
  function choose(kind) {
    const label = kind === 'avatar' ? 'ảnh đại diện' : 'ảnh bìa';
    if (!user[kind]) return pick(kind);
    Alert.alert(kind === 'avatar' ? 'Ảnh đại diện' : 'Ảnh bìa', undefined, [
      { text: 'Chọn ảnh khác', onPress: () => pick(kind) },
      { text: 'Gỡ ' + label, style: 'destructive', onPress: () => save(kind, null) },
      { text: 'Hủy', style: 'cancel' },
    ]);
  }

  return (
    <ScrollView
      style={{ flex: 1, backgroundColor: tc(cream) }}
      contentContainerStyle={{ paddingBottom: 28 }}
      showsVerticalScrollIndicator={false}
    >
      {/* Ảnh bìa, mép dưới cong lên ở giữa */}
      <View style={{ height: coverHeight, overflow: 'hidden' }}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={user.cover ? 'Đổi ảnh bìa' : 'Thêm ảnh bìa'}
          disabled={!!busy}
          onPress={() => choose('cover')}
          style={StyleSheet.absoluteFill}
        >
          {user.cover ? (
            <Image source={{ uri: user.cover }} resizeMode="cover" style={StyleSheet.absoluteFill} />
          ) : (
            <LinearGradient
              colors={[tc('#c9a8f2'), tc('#a98ee8'), tc('#8f9be8')]}
              start={{ x: 0, y: 0 }}
              end={{ x: 1, y: 1 }}
              style={[StyleSheet.absoluteFill, { alignItems: 'center', paddingTop: top + 80 }]}
            >
              <View style={p.addCover}>
                <Ionicons name="camera" size={26} color="white" />
              </View>
            </LinearGradient>
          )}
          {busy === 'cover' ? (
            <View style={[StyleSheet.absoluteFill, p.loading]}>
              <ActivityIndicator color="white" />
            </View>
          ) : null}
        </Pressable>
        <View
          pointerEvents="none"
          style={{
            position: 'absolute',
            top: coverHeight - 64,
            left: -width / 2,
            width: width * 2,
            height: width * 2,
            borderRadius: width,
            backgroundColor: tc(cream),
          }}
        />
        <View pointerEvents="box-none" style={[s.row, { paddingTop: top + 10, paddingHorizontal: 18 }]}>
          <Text accessibilityRole="header" style={p.coverTitle}>
            Hồ sơ
          </Text>
          <Pressable
            accessibilityLabel="Cài đặt"
            accessibilityRole="button"
            onPress={() => router.push('/settings')}
            style={{ width: 48, height: 48, alignItems: 'center', justifyContent: 'center' }}
          >
            <Ionicons name="settings-outline" size={28} color="white" />
          </Pressable>
        </View>
      </View>

      <View style={{ width: '100%', maxWidth: 600, alignSelf: 'center', paddingHorizontal: 16 }}>
        <View style={{ alignItems: 'center', marginTop: -avatar * 0.72 }}>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={user.avatar ? 'Đổi ảnh đại diện' : 'Thêm ảnh đại diện'}
            disabled={!!busy}
            onPress={() => choose('avatar')}
          >
            <View
              style={{
                width: avatar,
                height: avatar,
                borderRadius: avatar / 2,
                borderWidth: 5,
                borderColor: tc('#ffffff'),
                backgroundColor: tc('#efe2ff'),
                alignItems: 'center',
                justifyContent: 'center',
                overflow: 'hidden',
              }}
            >
              {user.avatar ? (
                <Image source={{ uri: user.avatar }} style={StyleSheet.absoluteFill} />
              ) : (
                <Ionicons name="person" size={68} color={tc('#a274e0')} />
              )}
              {busy === 'avatar' ? (
                <View style={[StyleSheet.absoluteFill, p.loading]}>
                  <ActivityIndicator color="white" />
                </View>
              ) : null}
            </View>
            <View style={p.edit}>
              <Ionicons name={user.avatar ? 'pencil' : 'camera'} size={18} color={tc('#5b1fb0')} />
            </View>
          </Pressable>
          <Text style={{ fontSize: 30, fontWeight: '900', color: tc(deep), marginTop: 8 }}>{name}</Text>
          <Text style={{ fontSize: 16, color: tc('#6b6472'), marginTop: 2 }}>@{user.username}</Text>
          <View style={p.level}>
            <Text style={{ color: tc('#3f1a63'), fontWeight: '700', fontSize: 15 }}>
              Lv.{reading.level} · {reading.title}
            </Text>
          </View>
          {reading.minutesToNext ? (
            <View style={{ width: 170, marginTop: 8, gap: 4, alignItems: 'center' }}>
              <View style={p.track}>
                <View style={[p.fill, { width: `${Math.round(reading.progress * 100)}%` }]} />
              </View>
              <Text style={{ fontSize: 12, color: tc('#7b7283') }}>
                Còn {reading.minutesToNext} phút đọc để lên Lv.{reading.level + 1}
              </Text>
            </View>
          ) : null}
        </View>

        <View style={[s.row, { marginTop: 18, marginBottom: 20 }]}>
          {stats.map(([label, count], i) => (
            <View
              key={label}
              style={{ flex: 1, alignItems: 'center', borderLeftWidth: i ? 1 : 0, borderColor: tc('#ddd5e2') }}
            >
              <Text style={{ fontWeight: '900', fontSize: 26, color: tc(deep) }}>{count}</Text>
              <Text style={{ fontSize: 15, color: tc('#5f5866') }}>{label}</Text>
            </View>
          ))}
        </View>

        <WeekCard {...reading} />
        <AchievementsCard enabled={focused} />

        {/* TT1: số dư ví xu, bấm để nạp và xem lịch sử giao dịch */}
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Ví xu, số dư ${wallet.data ? wallet.data.coins : 'đang tải'} xu. Nạp xu`}
          onPress={() => router.push('/wallet')}
          style={p.wallet}
        >
          <View style={p.walletIcon}>
            <Ionicons name="wallet" size={24} color="#ffd166" />
          </View>
          <View style={{ flex: 1 }}>
            <Text style={{ color: '#e9d5ff', fontSize: 13, fontWeight: '700' }}>Ví xu</Text>
            <Text style={{ color: '#fff', fontSize: 22, fontWeight: '900' }}>
              {wallet.data ? formatCoins(wallet.data.coins) : '–'} xu
            </Text>
          </View>
          <View style={p.walletButton}>
            <Ionicons name="add" size={18} color={tc('#3f0b52')} />
            <Text style={{ color: tc('#3f0b52'), fontWeight: '800' }}>Nạp xu</Text>
          </View>
        </Pressable>

        {user?.emailVerified === false && (
          <Pressable accessibilityRole="button" onPress={() => router.push('/verify-email')}
            style={{ flexDirection: 'row', alignItems: 'center', gap: 10, padding: 12, borderRadius: 16, backgroundColor: tc('#fff1dc'), borderWidth: 1, borderColor: tc('#f3d39a') }}>
            <Ionicons name="mail-unread-outline" size={22} color={tc('#a15c00')} />
            <Text style={{ flex: 1, color: tc('#6b3d00'), fontWeight: '700' }}>Xác minh email để nhận xu miễn phí và đăng truyện</Text>
            <Ionicons name="chevron-forward" size={18} color={tc('#a15c00')} />
          </Pressable>
        )}

        <Text style={p.section}>Thư viện</Text>
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 10 }}>
          {shortcuts.map(([icon, title, bg, color, href]) => (
            <Pressable
              key={title}
              accessibilityRole="button"
              onPress={() => router.push(href)}
              style={[p.tile, { backgroundColor: bg }]}
            >
              <Ionicons name={icon} size={34} color={color} />
              <Text style={{ fontSize: 16, fontWeight: '600', color: tc(deep) }}>{title}</Text>
            </Pressable>
          ))}
        </View>

        <View style={{ marginTop: 18, borderTopWidth: 1, borderColor: tc('#e6dfe2') }}>
          <Pressable
            accessibilityRole="button"
            onPress={() => router.push('/settings')}
            style={[p.option, p.optionLine]}
          >
            <Ionicons name="book-outline" size={26} color={tc(deep)} />
            <Text style={p.optionText}>Cài đặt đọc truyện</Text>
            <Ionicons name="chevron-forward" size={20} color={tc('#4b4452')} />
          </Pressable>
          <Pressable accessibilityRole="button" onPress={theme.pick} style={p.option}>
            <Ionicons name="moon-outline" size={26} color={tc(deep)} />
            <Text style={p.optionText}>Chế độ tối</Text>
            <Text style={{ fontSize: 15, color: tc('#7b7283') }}>{theme.label}</Text>
            <Ionicons name="chevron-forward" size={20} color={tc('#4b4452')} />
          </Pressable>
        </View>
      </View>
    </ScrollView>
  );
}

const p = themed(() => StyleSheet.create({
  wallet: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    marginTop: 14,
    padding: 14,
    borderRadius: 18,
    backgroundColor: tc('#3f0b52'),
  },
  walletIcon: {
    width: 46,
    height: 46,
    borderRadius: 23,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: '#ffffff22',
  },
  walletButton: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    minHeight: 40,
    paddingHorizontal: 14,
    borderRadius: 20,
    backgroundColor: '#ffd166',
  },
  coverTitle: {
    color: 'white',
    fontSize: 30,
    fontWeight: '900',
    textShadowColor: tc('#0006'),
    textShadowRadius: 6,
  },
  edit: {
    position: 'absolute',
    right: 2,
    bottom: 4,
    width: 38,
    height: 38,
    borderRadius: 19,
    borderWidth: 3,
    borderColor: tc('#ffffff'),
    backgroundColor: tc('#e6d4ff'),
    alignItems: 'center',
    justifyContent: 'center',
  },
  addCover: {
    width: 52,
    height: 52,
    borderRadius: 26,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: tc('#ffffff33'),
  },
  loading: { alignItems: 'center', justifyContent: 'center', backgroundColor: tc('#0005') },
  level: {
    marginTop: 10,
    paddingHorizontal: 18,
    paddingVertical: 6,
    borderRadius: 16,
    backgroundColor: tc('#e4d2fb'),
  },
  track: { width: '100%', height: 6, borderRadius: 3, backgroundColor: tc('#eadff7'), overflow: 'hidden' },
  fill: { height: '100%', borderRadius: 3, backgroundColor: tc('#8a3fd6') },
  week: { backgroundColor: '#4a1d68', borderRadius: 24, padding: 20, paddingBottom: 14 },
  section: { fontSize: 22, fontWeight: '900', color: tc(deep), marginTop: 24, marginBottom: 12 },
  tile: { flexGrow: 1, flexBasis: '30%', alignItems: 'center', gap: 10, paddingVertical: 20, borderRadius: 18 },
  option: { flexDirection: 'row', alignItems: 'center', gap: 16, minHeight: 60, paddingHorizontal: 6 },
  optionLine: { borderBottomWidth: StyleSheet.hairlineWidth, borderColor: tc('#e6dfe2') },
  optionText: { flex: 1, fontSize: 17, fontWeight: '500', color: tc(deep) },
}));

// Hồ sơ khi chưa đăng nhập
const ink = '#1d1228';
const brand = '#6a1fc9';

function MenuRow({ icon, color, bg, title, onPress, right, last }) {
  return (
    <Pressable
      onPress={onPress}
      disabled={!onPress}
      accessibilityRole={onPress ? 'button' : undefined}
      style={[g.menuRow, !last && g.divider]}
    >
      <View style={[g.menuIcon, { backgroundColor: bg }]}>
        <Ionicons name={icon} size={24} color={color} />
      </View>
      <Text style={g.menuText}>{title}</Text>
      {right ?? <Ionicons name="chevron-forward" size={20} color={tc('#4b4452')} />}
    </Pressable>
  );
}

function Guest() {
  const theme = useThemePicker('/profile');
  const { top } = useSafeAreaInsets();

  return (
    <ScrollView
      style={{ flex: 1, backgroundColor: tc('#f6f4fc') }}
      contentContainerStyle={{ paddingBottom: 28 }}
      showsVerticalScrollIndicator={false}
    >
      <LinearGradient
        colors={[tc('#ead6ff'), tc('#c9c2fb'), tc('#a9b3f8')]}
        start={{ x: 0, y: 0 }}
        end={{ x: 1, y: 1 }}
        style={{ paddingTop: top + 28, paddingHorizontal: 22, paddingBottom: 150 }}
      >
        <View style={s.row}>
          <Text accessibilityRole="header" style={{ fontSize: 30, fontWeight: '900', color: tc(ink) }}>
            Hồ sơ
          </Text>
          <Pressable
            accessibilityLabel="Cài đặt"
            accessibilityRole="button"
            onPress={() => router.push('/settings')}
            style={g.gear}
          >
            <Ionicons name="settings-outline" size={24} color={tc(ink)} />
          </Pressable>
        </View>
      </LinearGradient>

      <View style={g.card}>
        <View style={{ flexDirection: 'row', alignItems: 'flex-end', gap: 14 }}>
          <View style={g.avatar}>
            <Ionicons name="person" size={58} color={tc('#8a3fd6')} />
          </View>
        </View>
        <Text style={{ fontSize: 16, lineHeight: 23, color: tc('#6b6472'), marginTop: 14 }}>
          Đăng nhập để lưu truyện yêu thích và đồng bộ lịch sử đọc.
        </Text>
        <View style={{ flexDirection: 'row', gap: 10, marginTop: 20 }}>
          <Pressable
            accessibilityRole="button"
            onPress={() => router.push('/login')}
            style={[g.button, { backgroundColor: tc(brand) }]}
          >
            <Text style={[g.buttonText, { color: 'white' }]}>Đăng nhập</Text>
          </Pressable>
          <Pressable
            accessibilityRole="button"
            onPress={() => router.push('/register')}
            style={[g.button, { backgroundColor: tc('#efe4ff') }]}
          >
            <Text style={[g.buttonText, { color: tc(brand) }]}>Đăng ký</Text>
          </Pressable>
        </View>
      </View>

      <Text style={g.section}>Thư viện</Text>
      <View style={g.group}>
        <MenuRow
          icon="time-outline"
          color={tc('#7a2fd0')}
          bg={tc('#f1e8ff')}
          title="Lịch sử đọc"
          onPress={() => router.push('/login')}
        />
        <MenuRow
          last
          icon="heart-outline"
          color={tc('#d6336c')}
          bg={tc('#ffe6f0')}
          title="Truyện yêu thích"
          onPress={() => router.push('/login')}
        />
      </View>

      <Text style={g.section}>Tùy chọn</Text>
      <View style={g.group}>
        <MenuRow
          icon="book-outline"
          color={tc('#3f51c9')}
          bg={tc('#e6e9ff')}
          title="Cài đặt đọc truyện"
          onPress={() => router.push('/settings')}
        />
        <MenuRow
          icon="moon-outline"
          color={tc('#7a2fd0')}
          bg={tc('#f1e8ff')}
          title={'Chế độ tối · ' + theme.label}
          onPress={theme.pick}
        />
        <MenuRow
          last
          icon="help-circle-outline"
          color={tc('#139a74')}
          bg={tc('#ddf7ee')}
          title="Trợ giúp"
          onPress={() => router.push('/help')}
        />
      </View>
    </ScrollView>
  );
}

const s = themed(() => StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  muted: { fontSize: 14, color: tc('#68636b') },
}));

const g = themed(() => StyleSheet.create({
  gear: {
    width: 50,
    height: 50,
    borderRadius: 25,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: tc('#ffffff99'),
  },
  card: {
    marginTop: -100,
    backgroundColor: tc('#ffffff'),
    borderRadius: 30,
    paddingHorizontal: 20,
    paddingBottom: 24,
  },
  avatar: {
    width: 110,
    height: 110,
    borderRadius: 55,
    marginTop: -50,
    borderWidth: 6,
    borderColor: tc('#ffffff'),
    backgroundColor: tc('#efe2ff'),
    alignItems: 'center',
    justifyContent: 'center',
  },
  button: { flex: 1, height: 52, borderRadius: 14, alignItems: 'center', justifyContent: 'center' },
  buttonText: { fontSize: 18, fontWeight: '800' },
  section: { fontSize: 21, fontWeight: '900', color: tc(ink), marginTop: 26, marginBottom: 12, marginHorizontal: 22 },
  group: { backgroundColor: tc('#ffffff'), borderRadius: 18, marginHorizontal: 14, paddingHorizontal: 12 },
  menuRow: { flexDirection: 'row', alignItems: 'center', gap: 14, minHeight: 62, paddingVertical: 8 },
  divider: { borderBottomWidth: StyleSheet.hairlineWidth, borderColor: tc('#e3dfe8') },
  menuIcon: { width: 44, height: 40, borderRadius: 11, alignItems: 'center', justifyContent: 'center' },
  menuText: { flex: 1, fontSize: 17, fontWeight: '700', color: tc(ink) },
}));
