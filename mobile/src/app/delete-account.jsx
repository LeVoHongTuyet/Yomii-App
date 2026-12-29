import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import { useState } from 'react';
import { Alert, KeyboardAvoidingView, Platform, ScrollView, View } from 'react-native';
import Button from '../components/Button';
import Input from '../components/Input';
import Text from '../components/ThemedText';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';

const LOST = [
  'Hồ sơ, ảnh đại diện và ảnh bìa',
  'Truyện yêu thích, lịch sử đọc, đánh giá',
  'Bình luận bạn đã viết (bị ẩn khỏi truyện)',
  'Hộp thư thông báo và thông báo chương mới',
];

// GM1: người dùng tự xóa tài khoản, phải nhập mật khẩu và xác nhận lần nữa
export default function DeleteAccount() {
  const { user, deleteAccount } = useAuth();
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  // Tài khoản Google chưa đặt mật khẩu thì gõ tên đăng nhập để xác nhận
  const noPassword = user?.hasPassword === false;

  async function remove() {
    setBusy(true);
    setError('');
    try {
      await deleteAccount(password);
      router.dismissTo('/profile');
      Alert.alert('Đã xóa tài khoản', 'Tài khoản của bạn đã bị xóa. Cảm ơn bạn đã đọc truyện cùng Yomii.');
    } catch (e) {
      setError(e.message);
      setBusy(false);
    }
  }

  function confirm() {
    if (!password) return setError(noPassword ? 'Vui lòng nhập tên đăng nhập.' : 'Vui lòng nhập mật khẩu.');
    Alert.alert('Xóa tài khoản vĩnh viễn?', 'Bạn sẽ không đăng nhập lại được bằng tài khoản ' + (user?.username || '') + '.', [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa tài khoản', style: 'destructive', onPress: remove },
    ]);
  }

  return (
    <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined} style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Xóa tài khoản' }} />
      <ScrollView contentContainerStyle={{ padding: 20, gap: 16 }} keyboardShouldPersistTaps="handled">
        <View style={{ alignItems: 'center', gap: 10 }}>
          <View style={{ width: 70, height: 70, borderRadius: 35, alignItems: 'center', justifyContent: 'center', backgroundColor: tc('#ffe3ea') }}>
            <Ionicons name="warning-outline" size={36} color={tc('#d3264f')} />
          </View>
          <Text style={{ fontSize: 20, fontWeight: '800', color: tc('#480c40') }}>Bạn muốn rời Yomii?</Text>
        </View>
        <View style={{ padding: 16, borderRadius: 16, backgroundColor: tc('#ffffff'), gap: 8 }}>
          <Text style={{ fontWeight: '800', color: tc('#480c40') }}>Khi xóa tài khoản, bạn sẽ mất:</Text>
          {LOST.map(line => (
            <View key={line} style={{ flexDirection: 'row', gap: 8 }}>
              <Ionicons name="close-circle" size={18} color={tc('#d3264f')} />
              <Text style={{ flex: 1, color: tc('#524959') }}>{line}</Text>
            </View>
          ))}
          <Text style={{ color: tc('#85627c'), marginTop: 4, lineHeight: 20 }}>
            Dữ liệu được giữ tạm trong thùng rác của quản trị viên rồi xóa hẳn. Nếu xóa nhầm, hãy liên hệ quản trị viên sớm để được khôi phục.
          </Text>
        </View>
        <Input label={noPassword ? `Gõ tên đăng nhập (${user?.username}) để xác nhận` : 'Nhập mật khẩu để xác nhận'} value={password}
          onChangeText={t => { setPassword(t); setError(''); }} secureTextEntry={!noPassword} autoCapitalize="none" />
        {!!error && <Text accessibilityLiveRegion="polite" style={{ color: tc('#d3264f') }}>{error}</Text>}
        <Button title="Xóa tài khoản" busy={busy} onPress={confirm} />
      </ScrollView>
    </KeyboardAvoidingView>
  );
}
