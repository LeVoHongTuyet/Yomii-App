import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { Alert, Image, Linking, Pressable, ScrollView, StyleSheet, Switch, View } from 'react-native';
import Text from '../components/ThemedText';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import Button from '../components/Button';
import Input from '../components/Input';
import Status from '../components/Status';
import { useAuth } from '../hooks/useAuth';
import { useSubmit } from '../hooks/useSubmit';
import { c as tc, themed, tw } from '../hooks/useTheme';
import { useThemePicker } from '../hooks/useThemePicker';
import { useChapterNotifications } from '../hooks/useChapterNotifications';

const cream = '#fbf7f3';
const ink = '#2b0f45';
const brand = '#5b1fb0';
const line = '#ece6f0';

// /settings: trang chính. ?edit=1: sửa hồ sơ. ?section=password: đổi mật khẩu
export default function Settings() {
  const { edit, section } = useLocalSearchParams();
  const { user, ready, sessionError, retrySession } = useAuth();

  if (!ready) return <Status error={sessionError} onRetry={retrySession} />;

  if (!user) {
    return (
      <ScrollView contentContainerClassName="gap-4 p-6 pb-12">
        <Stack.Screen options={{ title: 'Cài đặt' }} />
        <Button title="Đăng nhập" onPress={() => router.push('/login')} />
        <Button title="Đăng ký" outline onPress={() => router.push('/register')} />
        <View style={st.group}>
          <ThemeRow last />
        </View>
      </ScrollView>
    );
  }
  if (edit) return <EditProfile key={user.id} />;
  if (section === 'password') return <ChangePassword />;
  return <Main />;
}

// Chế độ tối (F10): Theo máy / Sáng / Tối
function ThemeRow({ last }) {
  const { label, pick } = useThemePicker('/settings');
  return <Row last={last} icon="moon-outline" title="Chế độ tối" value={label} onPress={pick} />;
}

function Row({ icon, title, onPress, value, right, last }) {
  return (
    <Pressable
      onPress={onPress}
      disabled={!onPress}
      accessibilityRole={onPress ? 'button' : undefined}
      style={[st.row, !last && st.divider]}
    >
      <View style={st.icon}>
        <Ionicons name={icon} size={23} color={tc(brand)} />
      </View>
      <Text style={st.rowText}>{title}</Text>
      {value ? <Text style={{ fontSize: 16, color: tc('#7b7283') }}>{value}</Text> : null}
      {right ?? <Ionicons name="chevron-forward" size={20} color={tc('#4b4452')} />}
    </Pressable>
  );
}

// Thông báo chương mới (F11): công tắc bật/tắt, bật thì xin quyền thông báo của máy
function NotifyRow() {
  const { enabled, enable, disable } = useChapterNotifications();
  const [busy, setBusy] = useState(false);
  const toggle = async (next) => {
    setBusy(true);
    try {
      if (!next) await disable();
      else if ((await enable()) === 'denied') {
        Alert.alert(
          'Chưa được phép gửi thông báo',
          'Hãy cho phép Yomii gửi thông báo trong phần cài đặt của điện thoại rồi bật lại.',
          [{ text: 'Để sau', style: 'cancel' }, { text: 'Mở cài đặt', onPress: () => Linking.openSettings() }],
        );
      }
    } catch (e) {
      Alert.alert('Thông báo', e?.message || 'Không bật được thông báo. Vui lòng thử lại.');
    } finally {
      setBusy(false);
    }
  };
  return (
    <Row
      last
      icon="notifications-outline"
      title="Thông báo chương mới"
      onPress={busy ? undefined : () => toggle(!enabled)}
      right={
        <Switch
          value={enabled}
          disabled={busy}
          onValueChange={toggle}
          accessibilityLabel="Thông báo chương mới"
          trackColor={{ true: tc(brand), false: tc('#d9d3df') }}
          thumbColor={tc('#ffffff')}
        />
      }
    />
  );
}

function Main() {
  const { user, logout } = useAuth();
  const { top, bottom } = useSafeAreaInsets();
  const name = [user.lastName, user.firstName].filter(Boolean).join(' ') || user.username;
  const cover = !!user.cover;

  const confirmLogout = () =>
    Alert.alert('Đăng xuất', 'Bạn có chắc muốn đăng xuất khỏi Yomii?', [
      { text: 'Hủy', style: 'cancel' },
      {
        text: 'Đăng xuất',
        style: 'destructive',
        onPress: async () => {
          await logout();
          router.back();
        },
      },
    ]);

  return (
    <View style={{ flex: 1, backgroundColor: tc(cream) }}>
      <Stack.Screen options={{ headerShown: false }} />
      <View style={[st.header, { paddingTop: top + 6 }]}>
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          onPress={() => (router.canGoBack() ? router.back() : router.replace('/profile'))}
          style={st.back}
        >
          <Ionicons name="chevron-back" size={30} color={tc(ink)} />
        </Pressable>
        <Text accessibilityRole="header" style={st.title}>
          Cài đặt
        </Text>
      </View>

      <ScrollView
        contentContainerStyle={{
          width: '100%',
          maxWidth: 600,
          alignSelf: 'center',
          paddingHorizontal: 16,
          paddingBottom: bottom + 20,
        }}
        showsVerticalScrollIndicator={false}
      >
        <LinearGradient
          colors={[tc('#f1e4ff'), tc('#e4d4fb'), tc('#efe6fd')]}
          start={{ x: 0, y: 0 }}
          end={{ x: 1, y: 1 }}
          style={st.card}
        >
          {cover ? (
            <>
              {/* Ảnh bìa người dùng làm nền, phủ tối bên trái để chữ trắng dễ đọc */}
              <Image source={{ uri: user.cover }} resizeMode="cover" style={StyleSheet.absoluteFill} />
              <LinearGradient
                colors={[tc('#1d0b33cc'), tc('#1d0b3366'), tc('#1d0b3300')]}
                start={{ x: 0, y: 0.5 }}
                end={{ x: 1, y: 0.5 }}
                style={StyleSheet.absoluteFill}
              />
            </>
          ) : (
            <>
              {/* Chưa có ảnh bìa: trang trí trăng và sao */}
              <Ionicons name="moon" size={34} color={tc('#b98af0')} style={{ position: 'absolute', top: 14, right: 96 }} />
              <Ionicons name="star" size={16} color={tc('#a36ee6')} style={{ position: 'absolute', top: 18, right: 58 }} />
              <Ionicons name="star" size={13} color={tc('#a36ee6')} style={{ position: 'absolute', top: 54, right: 140 }} />
            </>
          )}

          <View style={st.avatar}>
            {user.avatar ? (
              <Image source={{ uri: user.avatar }} style={StyleSheet.absoluteFill} />
            ) : (
              <Ionicons name="person" size={46} color={tc('#a274e0')} />
            )}
          </View>
          <View style={{ flex: 1, gap: 2 }}>
            <Text numberOfLines={1} style={[{ fontSize: 25, fontWeight: '900', color: cover ? 'white' : tc(ink) }, cover && st.shadow]}>
              {name}
            </Text>
            <Text numberOfLines={1} style={[{ fontSize: 16, color: cover ? tc('#f1e8fb') : tc('#7b7283') }, cover && st.shadow]}>
              @{user.username}
            </Text>
          </View>
          <Pressable
            accessibilityLabel="Sửa hồ sơ"
            accessibilityRole="button"
            onPress={() => router.push('/settings?edit=1')}
            style={st.edit}
          >
            <Ionicons name="pencil" size={20} color={tc(brand)} />
          </Pressable>
        </LinearGradient>

        <Text style={st.section}>Tài khoản</Text>
        <View style={st.group}>
          <Row icon="person-outline" title="Thông tin cá nhân" onPress={() => router.push('/settings?edit=1')} />
          {user?.emailVerified === false && (
            <Row icon="mail-unread-outline" title="Xác minh email" value="Chưa xác minh" onPress={() => router.push('/verify-email')} />
          )}
          <Row
            icon="lock-closed-outline"
            title={user?.hasPassword === false ? 'Đặt mật khẩu' : 'Đổi mật khẩu'}
            onPress={() => router.push('/settings?section=password')}
          />
          <NotifyRow />
        </View>

        <Text style={st.section}>Trải nghiệm đọc</Text>
        <View style={st.group}>
          <Row icon="book-outline" title="Cài đặt đọc truyện" onPress={() => router.push('/reader-settings')} />
          <Row icon="ban-outline" title="Người đã chặn" onPress={() => router.push('/blocked')} />
          <ThemeRow />
          <Row
            last
            icon="globe-outline"
            title="Ngôn ngữ"
            value="Tiếng Việt"
            onPress={() => Alert.alert('Ngôn ngữ', 'Hiện Yomii chỉ hỗ trợ Tiếng Việt.')}
          />
        </View>

        <Text style={st.section}>Hỗ trợ</Text>
        <View style={st.group}>
          <Row
            icon="help-circle-outline"
            title="Trung tâm trợ giúp"
            onPress={() => router.push('/help')}
          />
          <Row
            last
            icon="shield-checkmark-outline"
            title="Chính sách bảo mật"
            onPress={() => router.push('/privacy')}
          />
        </View>

        <Text style={st.section}>Vùng nguy hiểm</Text>
        <View style={st.group}>
          <Row last icon="trash-outline" title="Xóa tài khoản" onPress={() => router.push('/delete-account')} />
        </View>

        <Pressable accessibilityRole="button" onPress={confirmLogout} style={st.logout}>
          <Ionicons name="log-out-outline" size={26} color={tc('#d3264f')} />
          <Text style={{ color: tc('#d3264f'), fontSize: 19, fontWeight: '800' }}>Đăng xuất</Text>
        </Pressable>
      </ScrollView>
    </View>
  );
}

function EditProfile() {
  const { user, updateProfile } = useAuth();
  const info = useSubmit();
  const [lastName, setLastName] = useState(user.lastName || '');
  const [firstName, setFirstName] = useState(user.firstName || '');
  const [message, setMessage] = useState('');

  const saveInfo = () =>
    info.submit(async () => {
      setMessage('');
      // Gửi lại ngày sinh để không bị xóa
      await updateProfile({ firstName, lastName, dob: user.dob });
      setMessage('Đã lưu hồ sơ.');
    });

  return (
    <ScrollView contentContainerClassName="gap-4 p-6 pb-12" keyboardShouldPersistTaps="handled">
      <Stack.Screen options={{ title: 'Thông tin cá nhân' }} />
      {message ? <Text {...tw('rounded-xl bg-green-50 p-3 text-green-700')}>{message}</Text> : null}
      <Input label="Họ" value={lastName} onChangeText={setLastName} />
      <Input label="Tên" value={firstName} onChangeText={setFirstName} />
      <Input label="Email" value={user.email || 'Chưa có'} editable={false} />
      {info.error ? <Text {...tw('text-red-700')}>{info.error}</Text> : null}
      <Button title="Lưu hồ sơ" busy={info.busy} onPress={saveInfo} />
    </ScrollView>
  );
}

function ChangePassword() {
  const { user, changePassword } = useAuth();
  // Tài khoản tạo bằng Google chưa có mật khẩu: đặt mật khẩu lần đầu, không hỏi mật khẩu cũ
  const first = user?.hasPassword === false;
  const secret = useSubmit();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [message, setMessage] = useState('');

  const savePassword = () =>
    secret.submit(async () => {
      setMessage('');
      await changePassword(first ? null : current, next);
      setCurrent('');
      setNext('');
      setMessage(first ? 'Đã đặt mật khẩu. Giờ bạn đăng nhập được bằng tên đăng nhập ' + user.username + ' và mật khẩu này.' : 'Đã đổi mật khẩu.');
    });

  return (
    <ScrollView contentContainerClassName="gap-4 p-6 pb-12" keyboardShouldPersistTaps="handled">
      <Stack.Screen options={{ title: first ? 'Đặt mật khẩu' : 'Đổi mật khẩu' }} />
      {message ? <Text {...tw('rounded-xl bg-green-50 p-3 text-green-700')}>{message}</Text> : null}
      {first ? <Text {...tw('text-gray-600')}>Bạn đang đăng nhập bằng Google. Đặt mật khẩu để đăng nhập được cả bằng tên đăng nhập.</Text>
        : <Input label="Mật khẩu hiện tại" secureTextEntry value={current} onChangeText={setCurrent} />}
      <Input label="Mật khẩu mới (ít nhất 8 ký tự)" secureTextEntry value={next} onChangeText={setNext} />
      {secret.error ? <Text {...tw('text-red-700')}>{secret.error}</Text> : null}
      <Button title={first ? 'Đặt mật khẩu' : 'Đổi mật khẩu'} busy={secret.busy} onPress={savePassword} />
    </ScrollView>
  );
}

const st = themed(() => StyleSheet.create({
  header: { alignItems: 'center', justifyContent: 'center', paddingBottom: 12 },
  back: { position: 'absolute', left: 10, bottom: 8, width: 48, height: 48, justifyContent: 'center' },
  title: { fontSize: 30, fontWeight: '900', color: tc(ink) },
  card: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
    padding: 18,
    borderRadius: 26,
    overflow: 'hidden',
  },
  avatar: {
    width: 96,
    height: 96,
    borderRadius: 48,
    borderWidth: 4,
    borderColor: tc('#ffffff'),
    backgroundColor: tc('#efe2ff'),
    alignItems: 'center',
    justifyContent: 'center',
    overflow: 'hidden',
  },
  edit: {
    width: 50,
    height: 50,
    borderRadius: 25,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: tc('#e6d4ff'),
    borderWidth: 1,
    borderColor: tc('#ffffffaa'),
  },
  shadow: { textShadowColor: tc('#0008'), textShadowRadius: 6 },
  section: { fontSize: 22, fontWeight: '900', color: tc(ink), marginTop: 22, marginBottom: 12, marginLeft: 6 },
  group: {
    backgroundColor: tc('#ffffff'),
    borderRadius: 20,
    borderWidth: 1,
    borderColor: tc(line),
    paddingHorizontal: 14,
  },
  row: { flexDirection: 'row', alignItems: 'center', gap: 16, minHeight: 64, paddingVertical: 8 },
  divider: { borderBottomWidth: 1, borderColor: tc(line) },
  icon: {
    width: 46,
    height: 44,
    borderRadius: 12,
    backgroundColor: tc('#f3ecfc'),
    alignItems: 'center',
    justifyContent: 'center',
  },
  rowText: { flex: 1, fontSize: 17, color: tc(ink) },
  logout: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 12,
    marginTop: 26,
    height: 62,
    borderRadius: 20,
    backgroundColor: tc('#fde3e9'),
  },
}));
