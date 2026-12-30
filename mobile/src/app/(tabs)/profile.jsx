import Ionicons from '@expo/vector-icons/Ionicons';
import { router, useIsFocused } from 'expo-router';
import { LinearGradient } from 'expo-linear-gradient';
import { useCallback, useEffect } from 'react';
import {
  ActivityIndicator,
  Alert,
  Animated,
  Image,
  Pressable,
  Share,
  StyleSheet,
  Text,
  View,
  useWindowDimensions,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useAuth } from '../../hooks/useAuth';
import { useHistory } from '../../hooks/useHistory';
import { useProfileImage } from '../../hooks/useProfileImage';
import { useStretchHeader } from '../../hooks/useStretchHeader';
import { useLoad } from '../../hooks/useLoad';
import { formatDuration, useReadingStats } from '../../hooks/useReadingStats';
import { getLibraryBooks } from '../../data/api';
import { buildShelves } from '../../services/library';
import ComingSoon from '../../components/ComingSoon';
import { CheckInCard, ContinueReading, MemberCard, vipDaysLeft } from '../../components/ProfileExtras';
import ThemePicker from '../../components/ThemePicker';
import { useTheme, useThemed } from '../../hooks/useTheme';
import Status from '../../components/Status';
import { useTabBarSpace } from '../../components/FloatingTabBar';

const cream = '#fbf7f3';
const deep = '#2b0f45';
const shortcuts = [
  ['time-outline', 'Lịch sử', '#efe6fb', '#5b1fb0', '/library'],
  ['heart-outline', 'Yêu thích', '#fde8ee', '#e0436e', '/activity?section=favorites'],
  ['chatbubble-ellipses-outline', 'Bình luận', '#e1eefc', '#1f5fae', '/activity?section=comments'],
  ['checkmark-circle-outline', 'Đã đọc xong', '#e1f5ee', '#0f6e56', '/library?tab=3'],
];

function invite(username) {
  Share.share({ message: 'Đọc truyện cùng mình trên Yomii nhé! Tài khoản của mình: @' + username }).catch(() => {});
}

function WeekCard({ week, weekSeconds, streak }) {
  const max = Math.max(...week.map((d) => d.seconds), 1);
  const p = useThemed(P);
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
  const tabSpace = useTabBarSpace();
  const t = useTheme();
  const p = useThemed(P);
  const { user, ready, sessionError, retrySession, getActivity, refreshProfile } = useAuth();
  const focused = useIsFocused();
  const { history } = useHistory();
  const reading = useReadingStats();
  // Tab vẫn được giữ trong bộ nhớ. Tải lại hoạt động khi quay về tab.
  const activity = useLoad(getActivity, { enabled: focused && !!user });
  const { top } = useSafeAreaInsets();
  const { width } = useWindowDimensions();
  const { busy, choose } = useProfileImage();
  const header = useStretchHeader();
  const recent = useLoad(
    useCallback(async () => {
      if (!user) return null;
      const books = await getLibraryBooks(history.map((entry) => entry.storyId));
      const [reading, , finished] = buildShelves(books, history, []);
      return { reading: reading.length, finished: finished.length, books: reading.filter((book) => book.entry) };
    }, [user, history]),
  );
  // Số xu và lượt điểm danh đổi theo ngày: lấy lại mỗi lần mở tab
  const userId = user?.id;
  useEffect(() => {
    if (focused && userId) refreshProfile().catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [focused, userId]);
  if (!ready) return <Status error={sessionError} onRetry={retrySession} />;
  if (!user) return <Guest />;

  const name = [user.lastName, user.firstName].filter(Boolean).join(' ') || user.username;
  const stats = [
    ['Đã đọc', recent.data?.finished ?? '–'],
    ['Yêu thích', activity.data?.favorites.length ?? '–'],
    ['Đang đọc', recent.data?.reading ?? '–'],
  ];
  const vip = vipDaysLeft(user.vipUntil) > 0;
  const coverHeight = top + 250;
  const avatar = 136;
  // Kéo quá đầu trang thì ảnh bìa giãn ra phủ kín, giống trang chi tiết truyện
  const coverTransform = header.stretch(coverHeight);

  return (
    <Animated.ScrollView
      style={{ flex: 1, backgroundColor: t.bg(cream) }}
      contentContainerStyle={{ paddingBottom: tabSpace }}
      showsVerticalScrollIndicator={false}
      scrollEventThrottle={16}
      onScroll={header.onScroll}
    >
      {/* Ảnh bìa, mép dưới cong lên ở giữa */}
      <View style={{ height: coverHeight }}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={user.cover ? 'Đổi ảnh bìa' : 'Thêm ảnh bìa'}
          disabled={!!busy}
          onPress={() => choose('cover')}
          style={StyleSheet.absoluteFill}
        >
          <Animated.View style={[StyleSheet.absoluteFill, { transform: coverTransform }]}>
            {user.cover ? (
              <Image source={{ uri: user.cover }} resizeMode="cover" style={StyleSheet.absoluteFill} />
            ) : (
              <LinearGradient
                colors={['#c9a8f2', '#a98ee8', '#8f9be8']}
                start={{ x: 0, y: 0 }}
                end={{ x: 1, y: 1 }}
                style={[StyleSheet.absoluteFill, { alignItems: 'center', paddingTop: top + 80 }]}
              >
                <View style={p.addCover}>
                  <Ionicons name="camera" size={26} color="white" />
                </View>
              </LinearGradient>
            )}
          </Animated.View>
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
            backgroundColor: t.bg(cream),
          }}
        />
        <View pointerEvents="box-none" style={[s.row, { paddingTop: top + 10, paddingHorizontal: 18 }]}>
          <Text accessibilityRole="header" style={p.coverTitle}>
            Hồ sơ
          </Text>
          <View style={{ flexDirection: 'row' }}>
            <Pressable
              accessibilityLabel="Chia sẻ hồ sơ"
              accessibilityRole="button"
              onPress={() => invite(user.username)}
              style={p.headerButton}
            >
              <Ionicons name="share-social-outline" size={26} color="white" />
            </Pressable>
            <Pressable
              accessibilityLabel="Cài đặt"
              accessibilityRole="button"
              onPress={() => router.push('/settings')}
              style={p.headerButton}
            >
              <Ionicons name="settings-outline" size={28} color="white" />
            </Pressable>
          </View>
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
                borderColor: vip ? '#e9b949' : t.bg(cream),
                backgroundColor: t.bg('#efe2ff'),
                alignItems: 'center',
                justifyContent: 'center',
                overflow: 'hidden',
              }}
            >
              {user.avatar ? (
                <Image source={{ uri: user.avatar }} style={StyleSheet.absoluteFill} />
              ) : (
                <Ionicons name="person" size={68} color="#a274e0" />
              )}
              {busy === 'avatar' ? (
                <View style={[StyleSheet.absoluteFill, p.loading]}>
                  <ActivityIndicator color="white" />
                </View>
              ) : null}
            </View>
            <View style={p.edit}>
              <Ionicons name={user.avatar ? 'pencil' : 'camera'} size={18} color="#5b1fb0" />
            </View>
            {vip ? (
              <View style={[p.vip, { backgroundColor: '#e9b949' }]}>
                <Text style={{ color: '#4a2a00', fontSize: 12, fontWeight: '900' }}>VIP</Text>
              </View>
            ) : null}
          </Pressable>
          <Text style={{ fontSize: 30, fontWeight: '900', color: t.fg(deep), marginTop: vip ? 14 : 8 }}>{name}</Text>
          <Text style={{ fontSize: 16, color: t.fg('#6b6472'), marginTop: 2 }}>@{user.username}</Text>
          <View style={p.level}>
            <Text style={{ color: t.fg('#3f1a63'), fontWeight: '700', fontSize: 15 }}>
              Lv.{reading.level} · {reading.title}
            </Text>
          </View>
          {reading.minutesToNext ? (
            <View style={{ width: 170, marginTop: 8, gap: 4, alignItems: 'center' }}>
              <View style={p.track}>
                <View style={[p.fill, { width: `${Math.round(reading.progress * 100)}%` }]} />
              </View>
              <Text style={{ fontSize: 12, color: t.fg('#7b7283') }}>
                Còn {reading.minutesToNext} phút đọc để lên Lv.{reading.level + 1}
              </Text>
            </View>
          ) : null}
        </View>

        <View style={[s.row, { marginTop: 18 }]}>
          {stats.map(([label, count], i) => (
            <View
              key={label}
              style={{ flex: 1, alignItems: 'center', borderLeftWidth: i ? 1 : 0, borderColor: t.bg('#ddd5e2') }}
            >
              <Text style={{ fontWeight: '900', fontSize: 26, color: t.fg(deep) }}>{count}</Text>
              <Text style={{ fontSize: 15, color: t.fg('#5f5866') }}>{label}</Text>
            </View>
          ))}
        </View>

        <MemberCard coins={user.coins ?? 0} vipUntil={user.vipUntil} />
        <CheckInCard checkIn={user.checkIn} />
        <View style={{ height: 12 }} />
        <WeekCard {...reading} />
        <ContinueReading books={recent.data?.books} />

        <Text style={p.section}>Thư viện</Text>
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 10 }}>
          {shortcuts.map(([icon, title, bg, color, href]) => (
            <Pressable
              key={title}
              accessibilityRole="button"
              onPress={() => router.push(href)}
              style={[p.tile, { backgroundColor: t.bg(bg) }]}
            >
              <Ionicons name={icon} size={26} color={t.fg(color)} />
              <Text style={{ fontSize: 16, fontWeight: '600', color: t.fg(deep) }}>{title}</Text>
            </Pressable>
          ))}
        </View>

        <View style={{ marginTop: 18, borderTopWidth: 1, borderColor: t.bg('#e6dfe2') }}>
          <View style={[p.option, p.optionLine]}>
            <Ionicons name="receipt-outline" size={26} color={t.fg(deep)} />
            <Text style={p.optionText}>Lịch sử giao dịch</Text>
            <ComingSoon />
          </View>
          <Pressable
            accessibilityRole="button"
            onPress={() => router.push('/settings')}
            style={[p.option, p.optionLine]}
          >
            <Ionicons name="book-outline" size={26} color={t.fg(deep)} />
            <Text style={p.optionText}>Cài đặt đọc truyện</Text>
            <Ionicons name="chevron-forward" size={20} color={t.fg('#4b4452')} />
          </Pressable>
          <View style={[p.option, p.optionLine]}>
            <Ionicons name="moon-outline" size={26} color={t.fg(deep)} />
            <Text style={p.optionText}>Giao diện</Text>
            <ThemePicker />
          </View>
          <Pressable
            accessibilityRole="button"
            onPress={() => invite(user.username)}
            style={[p.option, p.optionLine]}
          >
            <Ionicons name="person-add-outline" size={26} color={t.fg(deep)} />
            <Text style={p.optionText}>Mời bạn bè</Text>
            <Ionicons name="chevron-forward" size={20} color={t.fg('#4b4452')} />
          </Pressable>
          <View style={p.option}>
            <Ionicons name="chatbox-ellipses-outline" size={26} color={t.fg(deep)} />
            <Text style={p.optionText}>Góp ý & báo lỗi</Text>
            <ComingSoon />
          </View>
        </View>
      </View>
    </Animated.ScrollView>
  );
}

const P = StyleSheet.create({
  coverTitle: {
    color: 'white',
    fontSize: 30,
    fontWeight: '900',
    textShadowColor: '#0006',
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
    borderColor: 'white',
    backgroundColor: '#e6d4ff',
    alignItems: 'center',
    justifyContent: 'center',
  },
  addCover: {
    width: 52,
    height: 52,
    borderRadius: 26,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: '#ffffff33',
  },
  loading: { alignItems: 'center', justifyContent: 'center', backgroundColor: '#0005' },
  level: {
    marginTop: 10,
    paddingHorizontal: 18,
    paddingVertical: 6,
    borderRadius: 16,
    backgroundColor: '#e4d2fb',
  },
  track: { width: '100%', height: 6, borderRadius: 3, backgroundColor: '#eadff7', overflow: 'hidden' },
  fill: { height: '100%', borderRadius: 3, backgroundColor: '#8a3fd6' },
  week: { backgroundColor: '#4a1d68', borderRadius: 24, padding: 20, paddingBottom: 14 },
  section: { fontSize: 22, fontWeight: '900', color: deep, marginTop: 24, marginBottom: 12 },
  tile: {
    flexGrow: 1,
    flexBasis: '40%',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    minHeight: 56,
    paddingHorizontal: 14,
    borderRadius: 18,
  },
  headerButton: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  vip: {
    position: 'absolute',
    bottom: -10,
    alignSelf: 'center',
    paddingHorizontal: 10,
    paddingVertical: 2,
    borderRadius: 10,
    backgroundColor: '#e9b949',
  },
  option: { flexDirection: 'row', alignItems: 'center', gap: 16, minHeight: 60, paddingHorizontal: 6 },
  optionLine: { borderBottomWidth: StyleSheet.hairlineWidth, borderColor: '#e6dfe2' },
  optionText: { flex: 1, fontSize: 17, fontWeight: '500', color: deep },
});

// Hồ sơ khi chưa đăng nhập
const ink = '#1d1228';
const brand = '#6a1fc9';

function MenuRow({ icon, color, bg, title, onPress, right, last }) {
  const t = useTheme();
  const g = useThemed(G);
  return (
    <Pressable
      onPress={onPress}
      disabled={!onPress}
      accessibilityRole={onPress ? 'button' : undefined}
      style={[g.menuRow, !last && g.divider]}
    >
      <View style={[g.menuIcon, { backgroundColor: t.bg(bg) }]}>
        <Ionicons name={icon} size={24} color={t.fg(color)} />
      </View>
      <Text style={g.menuText}>{title}</Text>
      {right ?? <Ionicons name="chevron-forward" size={20} color={t.fg('#4b4452')} />}
    </Pressable>
  );
}

function Guest() {
  const tabSpace = useTabBarSpace();
  const t = useTheme();
  const g = useThemed(G);
  const { top } = useSafeAreaInsets();
  const header = useStretchHeader();
  // Kéo quá đầu trang thì nền tím giãn ra phủ kín, giống ảnh bìa trang chi tiết truyện
  const headerHeight = top + 228;
  const help = () =>
    Alert.alert(
      'Trợ giúp',
      'Tạo tài khoản để lưu truyện yêu thích, bình luận và đồng bộ lịch sử đọc. Bạn vẫn có thể đọc truyện khi chưa đăng nhập.',
    );

  return (
    <Animated.ScrollView
      style={{ flex: 1, backgroundColor: t.bg('#f6f4fc') }}
      contentContainerStyle={{ paddingBottom: tabSpace }}
      showsVerticalScrollIndicator={false}
      onScroll={header.onScroll}
      scrollEventThrottle={16}
    >
      <View style={{ height: headerHeight, paddingTop: top + 28, paddingHorizontal: 22 }}>
        <Animated.View
          pointerEvents="none"
          style={[StyleSheet.absoluteFill, { transform: header.stretch(headerHeight) }]}
        >
          <LinearGradient
            colors={t.dark ? ['#3a2152', '#2c2a5c', '#24305a'] : ['#ead6ff', '#c9c2fb', '#a9b3f8']}
            start={{ x: 0, y: 0 }}
            end={{ x: 1, y: 1 }}
            style={StyleSheet.absoluteFill}
          />
          {/* Vòng tròn mờ trang trí, giãn theo nền khi kéo */}
          <View style={[g.bubble, { width: 170, height: 170, right: -50, top: -40, opacity: t.dark ? 0.08 : 0.35 }]} />
          <View style={[g.bubble, { width: 70, height: 70, right: 70, top: top + 96, opacity: t.dark ? 0.06 : 0.25 }]} />
        </Animated.View>
        <View style={s.row}>
          <Text accessibilityRole="header" style={{ fontSize: 30, fontWeight: '900', color: t.fg(ink) }}>
            Hồ sơ
          </Text>
          <Pressable
            accessibilityLabel="Cài đặt"
            accessibilityRole="button"
            onPress={() => router.push('/settings')}
            style={g.gear}
          >
            <Ionicons name="settings-outline" size={24} color={t.fg(ink)} />
          </Pressable>
        </View>
      </View>

      <View style={g.card}>
        <View style={{ flexDirection: 'row', alignItems: 'flex-end', gap: 14 }}>
          <View style={g.avatar}>
            <Ionicons name="person" size={58} color="#8a3fd6" />
          </View>
        </View>
        <Text style={{ fontSize: 16, lineHeight: 23, color: t.fg('#6b6472'), marginTop: 14 }}>
          Đăng nhập để lưu truyện yêu thích và đồng bộ lịch sử đọc.
        </Text>
        <View style={{ flexDirection: 'row', gap: 10, marginTop: 20 }}>
          <Pressable
            accessibilityRole="button"
            onPress={() => router.push('/login')}
            style={[g.button, { backgroundColor: brand }]}
          >
            <Text style={[g.buttonText, { color: 'white' }]}>Đăng nhập</Text>
          </Pressable>
          <Pressable
            accessibilityRole="button"
            onPress={() => router.push('/register')}
            style={[g.button, { backgroundColor: t.bg('#efe4ff') }]}
          >
            <Text style={[g.buttonText, { color: t.fg(brand) }]}>Đăng ký</Text>
          </Pressable>
        </View>
      </View>

      <Text style={g.section}>Thư viện</Text>
      <View style={g.group}>
        <MenuRow
          icon="time-outline"
          color="#7a2fd0"
          bg="#f1e8ff"
          title="Lịch sử đọc"
          onPress={() => router.push('/login')}
        />
        <MenuRow
          last
          icon="heart-outline"
          color="#d6336c"
          bg="#ffe6f0"
          title="Truyện yêu thích"
          onPress={() => router.push('/login')}
        />
      </View>

      <Text style={g.section}>Tùy chọn</Text>
      <View style={g.group}>
        <MenuRow
          icon="book-outline"
          color="#3f51c9"
          bg="#e6e9ff"
          title="Cài đặt đọc truyện"
          onPress={() => router.push('/settings')}
        />
        <MenuRow icon="moon-outline" color="#7a2fd0" bg="#f1e8ff" title="Giao diện" right={<ThemePicker />} />
        <MenuRow last icon="help-circle-outline" color="#139a74" bg="#ddf7ee" title="Trợ giúp" onPress={help} />
      </View>
    </Animated.ScrollView>
  );
}

const s = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  muted: { fontSize: 14, color: '#68636b' },
});

const G = StyleSheet.create({
  bubble: { position: 'absolute', borderRadius: 999, backgroundColor: '#ffffff' },
  gear: {
    width: 50,
    height: 50,
    borderRadius: 25,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: '#ffffff99',
  },
  card: {
    marginTop: -100,
    backgroundColor: 'white',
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
    borderColor: 'white',
    backgroundColor: '#efe2ff',
    alignItems: 'center',
    justifyContent: 'center',
  },
  button: { flex: 1, height: 52, borderRadius: 14, alignItems: 'center', justifyContent: 'center' },
  buttonText: { fontSize: 18, fontWeight: '800' },
  section: { fontSize: 21, fontWeight: '900', color: ink, marginTop: 26, marginBottom: 12, marginHorizontal: 22 },
  group: { backgroundColor: 'white', borderRadius: 18, marginHorizontal: 14, paddingHorizontal: 12 },
  menuRow: { flexDirection: 'row', alignItems: 'center', gap: 14, minHeight: 62, paddingVertical: 8 },
  divider: { borderBottomWidth: StyleSheet.hairlineWidth, borderColor: '#e3dfe8' },
  menuIcon: { width: 44, height: 40, borderRadius: 11, alignItems: 'center', justifyContent: 'center' },
  menuText: { flex: 1, fontSize: 17, fontWeight: '700', color: ink },
});
