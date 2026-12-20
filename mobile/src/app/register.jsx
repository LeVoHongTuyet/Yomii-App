import { router } from 'expo-router';
import { useRef, useState } from 'react';
import { Keyboard, View } from 'react-native';

import AuthForm, { AuthField } from '../components/AuthForm';
import { useAuth } from '../hooks/useAuth';
import { useSubmit } from '../hooks/useSubmit';

export default function Register() {
  const { register } = useAuth();
  const { busy, error, submit } = useSubmit();
  const firstName = useRef(null);
  const username = useRef(null);
  const email = useRef(null);
  const password = useRef(null);
  const confirmPassword = useRef(null);
  const [form, setForm] = useState({ username: '', email: '', password: '', confirm: '', lastName: '', firstName: '' });
  const set = (name) => (value) => setForm((old) => ({ ...old, [name]: value }));

  const onRegister = () =>
    submit(async () => {
      const { confirm, ...account } = form;
      if (!account.username.trim()) throw new Error('Vui lòng nhập tên đăng nhập.');
      const mail = account.email.trim().toLowerCase();
      if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(mail)) throw new Error('Vui lòng nhập email hợp lệ.');
      if (account.password.length < 8) throw new Error('Mật khẩu cần ít nhất 8 ký tự.');
      if (account.password !== confirm) throw new Error('Mật khẩu nhập lại không khớp.');
      Keyboard.dismiss();
      const name = account.username.trim();
      await register({ ...account, username: name, email: mail });
      router.dismissTo({ pathname: '/login', params: { username: name, registered: '1' } });
    });

  return (
    <AuthForm registering busy={busy} error={error} onSubmit={onRegister}>
      <View style={{ flexDirection: 'row', gap: 10 }}>
        <View style={{ flex: 1 }}>
          <AuthField
            label="Họ"
            autoComplete="family-name"
            autoCapitalize="words"
            value={form.lastName}
            onChangeText={set('lastName')}
            nextRef={firstName}
          />
        </View>
        <View style={{ flex: 1 }}>
          <AuthField
            label="Tên"
            inputRef={firstName}
            autoComplete="given-name"
            autoCapitalize="words"
            value={form.firstName}
            onChangeText={set('firstName')}
            nextRef={username}
          />
        </View>
      </View>
      <AuthField
        label="Tên đăng nhập"
        inputRef={username}
        autoComplete="username"
        value={form.username}
        onChangeText={set('username')}
        nextRef={email}
      />
      <AuthField
        label="Email"
        icon="mail-outline"
        inputRef={email}
        autoComplete="email"
        keyboardType="email-address"
        textContentType="emailAddress"
        value={form.email}
        onChangeText={set('email')}
        nextRef={password}
      />
      <AuthField
        label="Mật khẩu (ít nhất 8 ký tự)"
        password
        inputRef={password}
        autoComplete="new-password"
        value={form.password}
        onChangeText={set('password')}
        nextRef={confirmPassword}
      />
      <AuthField
        label="Nhập lại mật khẩu"
        password
        inputRef={confirmPassword}
        autoComplete="new-password"
        value={form.confirm}
        onChangeText={set('confirm')}
        returnKeyType="go"
        onSubmitEditing={onRegister}
      />
    </AuthForm>
  );
}
