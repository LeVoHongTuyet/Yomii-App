import { router } from 'expo-router';
import { useState } from 'react';
import { ScrollView, Text, View } from 'react-native';

import Button from '../../components/Button';
import Input from '../../components/Input';
import Status from '../../components/Status';
import { useAuth } from '../../hooks/useAuth';
import { useSubmit } from '../../hooks/useSubmit';

export default function Profile() {
  const { user, ready } = useAuth();

  if (!ready) return <Status />;

  const name = [user?.lastName, user?.firstName].filter(Boolean).join(' ') || user?.username || 'Khách';

  return (
    <ScrollView contentContainerClassName="gap-4 p-6 pb-12" keyboardShouldPersistTaps="handled">
      <View className="items-center gap-2 rounded-2xl bg-white p-6">
        <View className="h-20 w-20 items-center justify-center rounded-full bg-violet-100">
          <Text className="text-3xl font-bold text-primary">{name.charAt(0).toUpperCase()}</Text>
        </View>
        <Text className="text-lg font-bold text-gray-900">{name}</Text>
        <Text className="text-gray-500">{user ? `@${user.username}` : 'Đăng nhập để dùng tài khoản'}</Text>
      </View>

      {user ? (
        <Account key={user.id} />
      ) : (
        <>
          <Button title="Đăng nhập" onPress={() => router.push('/login')} />
          <Button title="Đăng ký" outline onPress={() => router.push('/register')} />
        </>
      )}
    </ScrollView>
  );
}

// Phần chỉ hiện khi đã đăng nhập
function Account() {
  const { user, logout, updateProfile, changePassword } = useAuth();
  const info = useSubmit();
  const secret = useSubmit();
  const [lastName, setLastName] = useState(user.lastName || '');
  const [firstName, setFirstName] = useState(user.firstName || '');
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [message, setMessage] = useState('');

  const saveInfo = () =>
    info.submit(async () => {
      setMessage('');
      // Gửi lại ngày sinh để không bị xóa
      await updateProfile({ firstName, lastName, dob: user.dob });
      setMessage('Đã lưu hồ sơ.');
    });

  const savePassword = () =>
    secret.submit(async () => {
      setMessage('');
      await changePassword(current, next);
      setCurrent('');
      setNext('');
      setMessage('Đã đổi mật khẩu.');
    });

  return (
    <>
      {message ? <Text className="rounded-xl bg-green-50 p-3 text-green-700">{message}</Text> : null}

      <Text className="text-lg font-bold text-gray-900">Hồ sơ</Text>
      <Input label="Họ" value={lastName} onChangeText={setLastName} />
      <Input label="Tên" value={firstName} onChangeText={setFirstName} />
      {info.error ? <Text className="text-red-700">{info.error}</Text> : null}
      <Button title="Lưu hồ sơ" busy={info.busy} onPress={saveInfo} />

      <Text className="mt-4 text-lg font-bold text-gray-900">Đổi mật khẩu</Text>
      <Input label="Mật khẩu hiện tại" secureTextEntry value={current} onChangeText={setCurrent} />
      <Input label="Mật khẩu mới" secureTextEntry value={next} onChangeText={setNext} />
      {secret.error ? <Text className="text-red-700">{secret.error}</Text> : null}
      <Button title="Đổi mật khẩu" outline busy={secret.busy} onPress={savePassword} />

      <View className="mt-4">
        <Button title="Đăng xuất" outline onPress={logout} />
      </View>
    </>
  );
}
