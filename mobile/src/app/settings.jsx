import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import DateTimePicker, { DateTimePickerAndroid } from '@react-native-community/datetimepicker';
import { useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Image,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import Button from '../components/Button';
import ComingSoon from '../components/ComingSoon';
import Input from '../components/Input';
import Status from '../components/Status';
import { useAuth } from '../hooks/useAuth';
import { useProfileImage } from '../hooks/useProfileImage';
import { useReadingStats } from '../hooks/useReadingStats';
import { useSubmit } from '../hooks/useSubmit';
import { useTheme, useThemed } from '../hooks/useTheme';
import ThemePicker from '../components/ThemePicker';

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
      </ScrollView>
    );
  }
  if (edit) return <EditProfile key={user.id} />;
  if (section === 'password') return <ChangePassword />;
  return <Main />;
}

function Row({ icon, title, onPress, value, right, last }) {
  const t = useTheme();
  const st = useThemed(ST);
  return (
    <Pressable
      onPress={onPress}
      disabled={!onPress}
      accessibilityRole={onPress ? 'button' : undefined}
      style={[st.row, !last && st.divider]}
    >
      <View style={st.icon}>
        <Ionicons name={icon} size={23} color={t.fg(brand)} />
      </View>
      <Text style={st.rowText}>{title}</Text>
      {value ? <Text style={{ fontSize: 16, color: t.fg('#7b7283') }}>{value}</Text> : null}
      {right ?? <Ionicons name="chevron-forward" size={20} color={t.fg('#4b4452')} />}
    </Pressable>
  );
}

function Main() {
  const t = useTheme();
  const st = useThemed(ST);
  const { user, logout } = useAuth();
  const { top, bottom } = useSafeAreaInsets();
  const name = [user.lastName, user.firstName].filter(Boolean).join(' ') || user.username;
  const cover = !!user.cover;
  const soon = (title) => Alert.alert(title, 'Tính năng này đang được phát triển.');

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
    <View style={{ flex: 1, backgroundColor: t.bg(cream) }}>
      <Stack.Screen options={{ headerShown: false }} />
      <View style={[st.header, { paddingTop: top + 6 }]}>
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          onPress={() => (router.canGoBack() ? router.back() : router.replace('/profile'))}
          style={st.back}
        >
          <Ionicons name="chevron-back" size={30} color={t.fg(ink)} />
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
          colors={['#f1e4ff', '#e4d4fb', '#efe6fd'].map(t.bg)}
          start={{ x: 0, y: 0 }}
          end={{ x: 1, y: 1 }}
          style={st.card}
        >
          {cover ? (
            <>
              {/* Ảnh bìa người dùng làm nền, phủ tối bên trái để chữ trắng dễ đọc */}
              <Image source={{ uri: user.cover }} resizeMode="cover" style={StyleSheet.absoluteFill} />
              <LinearGradient
                colors={['#1d0b33cc', '#1d0b3366', '#1d0b3300']}
                start={{ x: 0, y: 0.5 }}
                end={{ x: 1, y: 0.5 }}
                style={StyleSheet.absoluteFill}
              />
            </>
          ) : (
            <>
              {/* Chưa có ảnh bìa: vòng tròn mờ trang trí */}
              <View pointerEvents="none" style={{ position: 'absolute', width: 120, height: 120, borderRadius: 60, right: -30, top: -40,
                backgroundColor: '#ffffff', opacity: t.dark ? 0.06 : 0.45 }} />
              <View pointerEvents="none" style={{ position: 'absolute', width: 54, height: 54, borderRadius: 27, right: 84, bottom: -18,
                backgroundColor: '#ffffff', opacity: t.dark ? 0.05 : 0.35 }} />
            </>
          )}

          <View style={st.avatar}>
            {user.avatar ? (
              <Image source={{ uri: user.avatar }} style={StyleSheet.absoluteFill} />
            ) : (
              <Ionicons name="person" size={46} color="#a274e0" />
            )}
          </View>
          <View style={{ flex: 1, gap: 2 }}>
            <Text numberOfLines={1} style={[{ fontSize: 25, fontWeight: '900', color: cover ? 'white' : t.fg(ink) }, cover && st.shadow]}>
              {name}
            </Text>
            <Text numberOfLines={1} style={[{ fontSize: 16, color: cover ? '#f1e8fb' : t.fg('#7b7283') }, cover && st.shadow]}>
              @{user.username}
            </Text>
          </View>
          <Pressable
            accessibilityLabel="Sửa hồ sơ"
            accessibilityRole="button"
            onPress={() => router.push('/settings?edit=1')}
            style={st.edit}
          >
            <Ionicons name="pencil" size={20} color={t.fg(brand)} />
          </Pressable>
        </LinearGradient>

        <Text style={st.section}>Tài khoản</Text>
        <View style={st.group}>
          <Row icon="person-outline" title="Thông tin cá nhân" onPress={() => router.push('/settings?edit=1')} />
          <Row
            icon="lock-closed-outline"
            title="Đổi mật khẩu"
            onPress={() => router.push('/settings?section=password')}
          />
          <Row last icon="notifications-outline" title="Thông báo" right={<ComingSoon />} />
        </View>

        <Text style={st.section}>Trải nghiệm đọc</Text>
        <View style={st.group}>
          <Row icon="book-outline" title="Cài đặt đọc truyện" onPress={() => soon('Cài đặt đọc truyện')} />
          <Row icon="moon-outline" title="Giao diện" right={<ThemePicker />} />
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
            onPress={() =>
              Alert.alert(
                'Trung tâm trợ giúp',
                'Bạn có thể tìm truyện ở tab Khám phá, đọc tiếp ở Tủ truyện và xem lịch sử, truyện yêu thích ở trang Cá nhân. Cần hỗ trợ thêm, vui lòng liên hệ quản trị viên.',
              )
            }
          />
          <Row
            last
            icon="shield-checkmark-outline"
            title="Chính sách bảo mật"
            onPress={() =>
              Alert.alert(
                'Chính sách bảo mật',
                'Yomii chỉ lưu thông tin tài khoản, ảnh bạn tải lên và hoạt động đọc để phục vụ việc đọc truyện. Mật khẩu được mã hóa và không chia sẻ cho bên thứ ba.',
              )
            }
          />
        </View>

        <Pressable accessibilityRole="button" onPress={confirmLogout} style={st.logout}>
          <Ionicons name="log-out-outline" size={26} color={t.fg('#d3264f')} />
          <Text style={{ color: t.fg('#d3264f'), fontSize: 19, fontWeight: '800' }}>Đăng xuất</Text>
        </Pressable>
      </ScrollView>
    </View>
  );
}

// "2006-06-27" ↔ Date theo giờ máy, để không bị lệch ngày vì múi giờ
function parseDate(text) {
  const [y, m, d] = String(text || '').split('-').map(Number);
  return y && m && d ? new Date(y, m - 1, d) : null;
}
const pad = (n) => String(n).padStart(2, '0');
const isoDate = (date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
const showDate = (date) => `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()}`;

function Field({ icon, children, locked, onPress, label, style }) {
  const t = useTheme();
  const ep = useThemed(EP);
  const Box = onPress ? Pressable : View;
  return (
    <Box
      accessibilityRole={onPress ? 'button' : undefined}
      accessibilityLabel={label}
      onPress={onPress}
      style={[ep.field, locked && ep.locked, style]}
    >
      {icon ? <Ionicons name={icon} size={22} color={t.fg('#8a3fd6')} /> : null}
      {children}
    </Box>
  );
}

function EditProfile() {
  const t = useTheme();
  const ep = useThemed(EP);
  const { top, bottom } = useSafeAreaInsets();
  const { user, updateProfile } = useAuth();
  const reading = useReadingStats();
  const { busy, choose } = useProfileImage();
  const info = useSubmit();
  const [lastName, setLastName] = useState(user.lastName || '');
  const [firstName, setFirstName] = useState(user.firstName || '');
  const [dob, setDob] = useState(() => parseDate(user.dob));
  const [picking, setPicking] = useState(false);
  const [toast, setToast] = useState('');
  const cover = !!user.cover;
  const name = [lastName.trim(), firstName.trim()].filter(Boolean).join(' ') || user.username;
  // Server chỉ nhận ngày sinh trước hôm nay
  const latest = new Date(new Date().getFullYear(), new Date().getMonth(), new Date().getDate() - 1);

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(''), 2000);
    return () => clearTimeout(timer);
  }, [toast]);

  function pickDate() {
    const value = dob || new Date(2005, 0, 1);
    if (Platform.OS === 'android') {
      DateTimePickerAndroid.open({ value, mode: 'date', maximumDate: latest, onValueChange: (_, date) => setDob(date) });
    } else {
      setPicking((open) => !open);
    }
  }

  const saveInfo = () =>
    info.submit(async () => {
      await updateProfile({ firstName: firstName.trim(), lastName: lastName.trim(), dob: dob ? isoDate(dob) : null });
      setToast('Đã lưu thay đổi');
    });

  return (
    <View style={{ flex: 1, backgroundColor: t.bg(cream) }}>
      <Stack.Screen options={{ headerShown: false }} />
      <View style={[ep.header, { paddingTop: top + 8 }]}>
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          onPress={() => (router.canGoBack() ? router.back() : router.replace('/settings'))}
          style={ep.back}
        >
          <Ionicons name="arrow-back" size={24} color={t.fg(brand)} />
        </Pressable>
        <Text accessibilityRole="header" style={ep.title}>
          Thông tin cá nhân
        </Text>
      </View>

      <ScrollView
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
        contentContainerStyle={{
          width: '100%',
          maxWidth: 600,
          alignSelf: 'center',
          paddingHorizontal: 16,
          paddingBottom: bottom + 24,
        }}
      >
        <View style={ep.card}>
          {cover ? (
            <>
              {/* Ảnh bìa làm nền, phủ tối bên trái để chữ trắng dễ đọc */}
              <Image source={{ uri: user.cover }} resizeMode="cover" style={StyleSheet.absoluteFill} />
              <LinearGradient
                colors={['#1d0b33cc', '#1d0b3366', '#1d0b3322']}
                start={{ x: 0, y: 0.5 }}
                end={{ x: 1, y: 0.5 }}
                style={StyleSheet.absoluteFill}
              />
            </>
          ) : null}
          {busy === 'cover' ? (
            <View style={[StyleSheet.absoluteFill, ep.loading]}>
              <ActivityIndicator color="white" />
            </View>
          ) : null}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={cover ? 'Đổi ảnh bìa' : 'Thêm ảnh bìa'}
            disabled={!!busy}
            onPress={() => choose('cover')}
            style={ep.coverButton}
          >
            <Ionicons name="image-outline" size={19} color="white" />
          </Pressable>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={user.avatar ? 'Đổi ảnh đại diện' : 'Thêm ảnh đại diện'}
            disabled={!!busy}
            onPress={() => choose('avatar')}
          >
            <View style={ep.avatar}>
              {user.avatar ? (
                <Image source={{ uri: user.avatar }} style={StyleSheet.absoluteFill} />
              ) : (
                <Ionicons name="person-outline" size={40} color="#a274e0" />
              )}
              {busy === 'avatar' ? (
                <View style={[StyleSheet.absoluteFill, ep.loading]}>
                  <ActivityIndicator color="white" />
                </View>
              ) : null}
            </View>
            <View style={ep.camera}>
              <Ionicons name="camera-outline" size={16} color="white" />
            </View>
          </Pressable>
          <View style={{ flex: 1, gap: 2, paddingRight: 30 }}>
            <Text numberOfLines={1} style={[ep.name, cover && ep.onCover, cover && { color: 'white' }]}>
              {name}
            </Text>
            <Text numberOfLines={1} style={[{ fontSize: 15, color: t.fg('#6b4a8a') }, cover && ep.onCover, cover && { color: '#f1e8fb' }]}>
              @{user.username}
            </Text>
            <View style={ep.level}>
              <Text style={{ fontSize: 13, color: t.fg(brand) }}>
                Lv.{reading.level} · {reading.title}
              </Text>
            </View>
          </View>
        </View>

        <Text style={ep.section}>Họ và tên</Text>
        <View style={{ flexDirection: 'row', gap: 10 }}>
          <View style={{ flex: 1 }}>
            <Text style={ep.label}>Họ</Text>
            <Field>
              <TextInput value={lastName} onChangeText={setLastName} maxLength={100} style={ep.input}
                accessibilityLabel="Họ" placeholder="Họ" placeholderTextColor={t.fg('#a59cad')} />
            </Field>
          </View>
          <View style={{ flex: 1 }}>
            <Text style={ep.label}>Tên</Text>
            <Field>
              <TextInput value={firstName} onChangeText={setFirstName} maxLength={100} style={ep.input}
                accessibilityLabel="Tên" placeholder="Tên" placeholderTextColor={t.fg('#a59cad')} />
            </Field>
          </View>
        </View>
        <Text style={ep.hint}>Tên hiển thị trên hồ sơ và bình luận.</Text>

        <Text style={ep.section}>Ngày sinh</Text>
        <Field icon="gift-outline" onPress={pickDate} label={'Ngày sinh: ' + (dob ? showDate(dob) : 'chưa đặt')}>
          <Text style={[ep.value, !dob && { color: t.fg('#a59cad') }]}>{dob ? showDate(dob) : 'Chọn ngày sinh'}</Text>
          <Ionicons name={picking ? 'chevron-up' : 'chevron-down'} size={20} color={t.fg('#996b96')} />
        </Field>
        {picking && Platform.OS === 'ios' ? (
          <View style={ep.picker}>
            <DateTimePicker
              value={dob || new Date(2005, 0, 1)}
              mode="date"
              display="spinner"
              locale="vi-VN"
              maximumDate={latest}
              themeVariant={t.dark ? 'dark' : 'light'}
              onValueChange={(_, date) => setDob(date)}
            />
            <Pressable accessibilityRole="button" onPress={() => setPicking(false)} style={ep.done}>
              <Text style={{ color: t.fg(brand), fontSize: 16, fontWeight: '700' }}>Xong</Text>
            </Pressable>
          </View>
        ) : null}

        <Text style={ep.section}>Tài khoản</Text>
        <Field icon="mail-outline" locked label={'Email: ' + (user.email || 'chưa có')}>
          <Text numberOfLines={1} ellipsizeMode="middle" style={[ep.value, { color: t.fg('#5f5866') }]}>
            {user.email || 'Chưa có'}
          </Text>
          <Ionicons name="lock-closed-outline" size={20} color={t.fg('#996b96')} />
        </Field>
        <Text style={ep.hint}>Email dùng để đăng nhập, không thể đổi.</Text>
        <Field icon="key-outline" onPress={() => router.push('/settings?section=password')} label="Đổi mật khẩu"
          style={{ marginTop: 14 }}>
          <Text style={ep.value}>Đổi mật khẩu</Text>
          <Ionicons name="chevron-forward" size={20} color={t.fg('#996b96')} />
        </Field>

        {info.error ? <Text style={{ color: t.fg('#c2264f'), marginTop: 16, marginLeft: 4 }}>{info.error}</Text> : null}
        <Pressable accessibilityRole="button" disabled={info.busy} onPress={saveInfo} style={ep.save}>
          {info.busy ? (
            <ActivityIndicator color="white" />
          ) : (
            <>
              <Ionicons name="checkmark" size={24} color="white" />
              <Text style={{ color: 'white', fontSize: 18, fontWeight: '800' }}>Lưu thay đổi</Text>
            </>
          )}
        </Pressable>
      </ScrollView>

      {toast ? (
        <View pointerEvents="none" accessibilityLiveRegion="polite" style={[ep.toast, { bottom: bottom + 28 }]}>
          <Ionicons name="checkmark-circle" size={18} color="white" />
          <Text style={{ color: 'white', fontWeight: '700', fontSize: 15 }}>{toast}</Text>
        </View>
      ) : null}
    </View>
  );
}

const EP = StyleSheet.create({
  header: { flexDirection: 'row', alignItems: 'center', gap: 14, paddingHorizontal: 16, paddingBottom: 8 },
  back: {
    width: 48,
    height: 48,
    borderRadius: 24,
    backgroundColor: '#efe4ff',
    alignItems: 'center',
    justifyContent: 'center',
  },
  title: { fontSize: 24, fontWeight: '800', color: ink },
  card: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 16,
    marginTop: 16,
    padding: 18,
    borderRadius: 26,
    backgroundColor: '#efe2ff',
    overflow: 'hidden',
  },
  coverButton: {
    position: 'absolute',
    top: 10,
    right: 10,
    width: 40,
    height: 40,
    borderRadius: 20,
    backgroundColor: '#2b0f4599',
    alignItems: 'center',
    justifyContent: 'center',
  },
  onCover: { textShadowColor: '#0008', textShadowRadius: 6 },
  avatar: {
    width: 92,
    height: 92,
    borderRadius: 46,
    backgroundColor: 'white',
    alignItems: 'center',
    justifyContent: 'center',
    overflow: 'hidden',
  },
  camera: {
    position: 'absolute',
    right: -2,
    bottom: 0,
    width: 30,
    height: 30,
    borderRadius: 15,
    borderWidth: 2,
    borderColor: 'white',
    backgroundColor: brand,
    alignItems: 'center',
    justifyContent: 'center',
  },
  loading: { alignItems: 'center', justifyContent: 'center', backgroundColor: '#0005' },
  name: { fontSize: 22, fontWeight: '800', color: ink },
  level: {
    alignSelf: 'flex-start',
    marginTop: 6,
    paddingHorizontal: 12,
    paddingVertical: 4,
    borderRadius: 12,
    backgroundColor: 'white',
  },
  section: { fontSize: 19, fontWeight: '800', color: ink, marginTop: 26, marginBottom: 10, marginLeft: 4 },
  label: { fontSize: 14, color: '#6b6472', marginBottom: 6, marginLeft: 4 },
  hint: { fontSize: 13, color: '#7b7283', marginTop: 8, marginLeft: 4 },
  field: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    minHeight: 56,
    paddingHorizontal: 16,
    borderRadius: 18,
    borderWidth: 1,
    borderColor: line,
    backgroundColor: 'white',
  },
  locked: { backgroundColor: '#f4eff6' },
  input: { flex: 1, minHeight: 54, fontSize: 17, color: ink },
  value: { flex: 1, fontSize: 17, color: ink },
  picker: { marginTop: 8, borderRadius: 18, borderWidth: 1, borderColor: line, backgroundColor: 'white' },
  done: { alignSelf: 'flex-end', minHeight: 44, justifyContent: 'center', paddingHorizontal: 18 },
  save: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 10,
    minHeight: 56,
    marginTop: 28,
    borderRadius: 28,
    backgroundColor: '#8a2be2',
  },
  toast: {
    position: 'absolute',
    alignSelf: 'center',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    paddingHorizontal: 18,
    paddingVertical: 11,
    borderRadius: 22,
    backgroundColor: '#2b0f45e6',
  },
});

function ChangePassword() {
  const { changePassword } = useAuth();
  const secret = useSubmit();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [message, setMessage] = useState('');

  const savePassword = () =>
    secret.submit(async () => {
      setMessage('');
      await changePassword(current, next);
      setCurrent('');
      setNext('');
      setMessage('Đã đổi mật khẩu.');
    });

  return (
    <ScrollView contentContainerClassName="gap-4 p-6 pb-12" keyboardShouldPersistTaps="handled">
      <Stack.Screen options={{ title: 'Đổi mật khẩu' }} />
      {message ? <Text className="rounded-xl bg-green-50 p-3 text-green-700">{message}</Text> : null}
      <Input label="Mật khẩu hiện tại" secureTextEntry value={current} onChangeText={setCurrent} />
      <Input label="Mật khẩu mới (ít nhất 8 ký tự)" secureTextEntry value={next} onChangeText={setNext} />
      {secret.error ? <Text className="text-red-700">{secret.error}</Text> : null}
      <Button title="Đổi mật khẩu" busy={secret.busy} onPress={savePassword} />
    </ScrollView>
  );
}

const ST = StyleSheet.create({
  header: { alignItems: 'center', justifyContent: 'center', paddingBottom: 12 },
  back: { position: 'absolute', left: 10, bottom: 8, width: 48, height: 48, justifyContent: 'center' },
  title: { fontSize: 30, fontWeight: '900', color: ink },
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
    borderColor: 'white',
    backgroundColor: '#efe2ff',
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
    backgroundColor: '#e6d4ff',
    borderWidth: 1,
    borderColor: '#ffffffaa',
  },
  shadow: { textShadowColor: '#0008', textShadowRadius: 6 },
  section: { fontSize: 22, fontWeight: '900', color: ink, marginTop: 22, marginBottom: 12, marginLeft: 6 },
  group: {
    backgroundColor: 'white',
    borderRadius: 20,
    borderWidth: 1,
    borderColor: line,
    paddingHorizontal: 14,
  },
  row: { flexDirection: 'row', alignItems: 'center', gap: 16, minHeight: 64, paddingVertical: 8 },
  divider: { borderBottomWidth: 1, borderColor: line },
  icon: {
    width: 46,
    height: 44,
    borderRadius: 12,
    backgroundColor: '#f3ecfc',
    alignItems: 'center',
    justifyContent: 'center',
  },
  rowText: { flex: 1, fontSize: 17, color: ink },
  logout: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 12,
    marginTop: 26,
    height: 62,
    borderRadius: 20,
    backgroundColor: '#fde3e9',
  },
});
