import { router } from 'expo-router';
import { useState } from 'react';
import { ScrollView, Text } from 'react-native';

import Button from '../components/Button';
import Input from '../components/Input';
import { useAuth } from '../hooks/useAuth';
import { useSubmit } from '../hooks/useSubmit';

export default function Login() {
  const { login } = useAuth();
  const { busy, error, submit } = useSubmit();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');

  const onLogin = () =>
    submit(async () => {
      await login(username.trim(), password);
      router.dismissTo('/profile');
    });

  return (
    <ScrollView contentContainerClassName="gap-4 p-6" keyboardShouldPersistTaps="handled">
      <Text className="mb-2 text-center text-3xl font-bold text-primary">yomii~</Text>
      <Input label="Tên đăng nhập" autoCapitalize="none" value={username} onChangeText={setUsername} />
      <Input label="Mật khẩu" secureTextEntry value={password} onChangeText={setPassword} />
      {error ? <Text className="text-red-700">{error}</Text> : null}
      <Button title="Đăng nhập" busy={busy} onPress={onLogin} />
      <Button title="Tạo tài khoản mới" outline onPress={() => router.push('/register')} />
    </ScrollView>
  );
}
