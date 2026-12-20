import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { Alert, Image, Pressable, ScrollView, StyleSheet, Switch, Text, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import Button from '../components/Button';
import Input from '../components/Input';
import Status from '../components/Status';
import { useAuth } from '../hooks/useAuth';
import { useSubmit } from '../hooks/useSubmit';

const cream = '#fbf7f3';
const ink = '#2b0f45';
const brand = '#5b1fb0';
const line = '#ece6f0';

// /settings: trang chính. ?edit=1: sửa hồ sơ. ?section=password: đổi mật khẩu
export default function Settings() {
  const { edit, section } = useLocalSearchParams();
  const { user, ready } = useAuth();

  if (!ready) return <Status />;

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
  return (
    <Pressable
      onPress={onPress}
      disabled={!onPress}
      accessibilityRole={onPress ? 'button' : undefined}
      style={[st.row, !last && st.divider]}
    >
      <View style={st.icon}>
        <Ionicons name={icon} size={23} color={brand} />
      </View>
      <Text style={st.rowText}>{title}</Text>
      {value ? <Text style={{ fontSize: 16, color: '#7b7283' }}>{value}</Text> : null}
      {right ?? <Ionicons name="chevron-forward" size={20} color="#4b4452" />}
    </Pressable>
  );
}

function Toggle({ value, onChange }) {
  return (
    <Switch
      value={value}
      onValueChange={onChange}
      trackColor={{ false: '#dcd8e0', true: '#8a2fd6' }}
      thumbColor="white"
      ios_backgroundColor="#dcd8e0"
    />
  );
}

function Main() {
  const { user, logout } = useAuth();
  const { top, bottom } = useSafeAreaInsets();
  const [notify, setNotify] = useState(true);
  const [dark, setDark] = useState(false);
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
    <View style={{ flex: 1, backgroundColor: cream }}>
      <Stack.Screen options={{ headerShown: false }} />
      <View style={[st.header, { paddingTop: top + 6 }]}>
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          hitSlop={10}
          onPress={() => (router.canGoBack() ? router.back() : router.replace('/profile'))}
          style={st.back}
        >
          <Ionicons name="chevron-back" size={30} color={ink} />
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
          colors={['#f1e4ff', '#e4d4fb', '#efe6fd']}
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
              {/* Chưa có ảnh bìa: trang trí trăng và sao */}
              <Ionicons name="moon" size={34} color="#b98af0" style={{ position: 'absolute', top: 14, right: 96 }} />
              <Ionicons name="sparkles" size={16} color="#a36ee6" style={{ position: 'absolute', top: 18, right: 58 }} />
              <Ionicons name="sparkles" size={13} color="#a36ee6" style={{ position: 'absolute', top: 54, right: 140 }} />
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
            <Text numberOfLines={1} style={[{ fontSize: 25, fontWeight: '900', color: cover ? 'white' : ink }, cover && st.shadow]}>
              {name}
            </Text>
            <Text numberOfLines={1} style={[{ fontSize: 16, color: cover ? '#f1e8fb' : '#7b7283' }, cover && st.shadow]}>
              @{user.username}
            </Text>
          </View>
          <Pressable
            accessibilityLabel="Sửa hồ sơ"
            accessibilityRole="button"
            onPress={() => router.push('/settings?edit=1')}
            style={st.edit}
          >
            <Ionicons name="pencil" size={20} color={brand} />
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
          <Row last icon="notifications-outline" title="Thông báo" right={<Toggle value={notify} onChange={setNotify} />} />
        </View>

        <Text style={st.section}>Trải nghiệm đọc</Text>
        <View style={st.group}>
          <Row icon="book-outline" title="Cài đặt đọc truyện" onPress={() => soon('Cài đặt đọc truyện')} />
          <Row icon="moon-outline" title="Chế độ tối" right={<Toggle value={dark} onChange={setDark} />} />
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
          <Ionicons name="log-out-outline" size={26} color="#d3264f" />
          <Text style={{ color: '#d3264f', fontSize: 19, fontWeight: '800' }}>Đăng xuất</Text>
        </Pressable>
        <Text style={{ textAlign: 'center', color: '#8a8290', fontSize: 15, marginTop: 14 }}>Yomii</Text>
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
      {message ? <Text className="rounded-xl bg-green-50 p-3 text-green-700">{message}</Text> : null}
      <Input label="Họ" value={lastName} onChangeText={setLastName} />
      <Input label="Tên" value={firstName} onChangeText={setFirstName} />
      <Input label="Email" value={user.email || 'Chưa có'} editable={false} />
      {info.error ? <Text className="text-red-700">{info.error}</Text> : null}
      <Button title="Lưu hồ sơ" busy={info.busy} onPress={saveInfo} />
    </ScrollView>
  );
}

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

const st = StyleSheet.create({
  header: { alignItems: 'center', justifyContent: 'center', paddingBottom: 12 },
  back: { position: 'absolute', left: 10, bottom: 10, width: 44, height: 44, justifyContent: 'center' },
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
