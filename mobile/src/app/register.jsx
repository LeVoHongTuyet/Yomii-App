import { router } from 'expo-router';
import { useState } from 'react';
import { ScrollView, Text } from 'react-native';

import Button from '../components/Button';
import Input from '../components/Input';
import { useAuth } from '../hooks/useAuth';
import { useSubmit } from '../hooks/useSubmit';

export default function Register() {
  const { register } = useAuth();
  const { busy, error, submit } = useSubmit();
  const [form, setForm] = useState({ username: '', password: '', confirm: '', lastName: '', firstName: '' });
  const set = (name) => (value) => setForm((old) => ({ ...old, [name]: value }));

  const onRegister = () =>
    submit(async () => {
      const { confirm, ...account } = form;
      if (account.password !== confirm) throw new Error('Mật khẩu nhập lại không khớp.');
      await register({ ...account, username: account.username.trim() });
      router.dismissTo('/profile');
    });

  return (
    <ScrollView contentContainerClassName="gap-4 p-6 pb-12" keyboardShouldPersistTaps="handled">
      <Input label="Tên đăng nhập" autoCapitalize="none" value={form.username} onChangeText={set('username')} />
      <Input label="Mật khẩu (ít nhất 8 ký tự)" secureTextEntry value={form.password} onChangeText={set('password')} />
      <Input label="Nhập lại mật khẩu" secureTextEntry value={form.confirm} onChangeText={set('confirm')} />
      <Input label="Họ" value={form.lastName} onChangeText={set('lastName')} />
      <Input label="Tên" value={form.firstName} onChangeText={set('firstName')} />
      {error ? <Text className="text-red-700">{error}</Text> : null}
      <Button title="Đăng ký" busy={busy} onPress={onRegister} />
    </ScrollView>
  );
}
