import { router, useLocalSearchParams } from 'expo-router';
import { useRef, useState } from 'react';
import { Keyboard } from 'react-native';
import AuthForm, { AuthField } from '../components/AuthForm';
import { useAuth } from '../hooks/useAuth';
import { useSubmit } from '../hooks/useSubmit';

export default function Login() {
  const { login } = useAuth();
  const { busy, error, submit } = useSubmit();
  const params = useLocalSearchParams();
  const [username, setUsername] = useState(params.username ?? '');
  const [password, setPassword] = useState('');
  const passwordRef = useRef(null);

  const [filledName, setFilledName] = useState(params.username);

  // Quay lại từ màn đăng ký: điền sẵn tên vừa tạo
  if (params.username !== filledName) {
    setFilledName(params.username);
    if (params.username) {
      setUsername(params.username);
      setPassword('');
    }
  }

  const onLogin = () =>
    submit(async () => {
      if (!username.trim() || !password) throw new Error('Vui lòng nhập tên đăng nhập và mật khẩu.');
      Keyboard.dismiss();
      await login(username.trim(), password);
      if (params.fromStory && router.canGoBack()) router.back();
      else router.dismissTo('/profile');
    });

  return (
    <AuthForm
      busy={busy}
      error={error}
      notice={params.registered ? 'Đăng ký thành công! Hãy đăng nhập để tiếp tục.' : null}
      onSubmit={onLogin}
      onGoogle={() => (params.fromStory && router.canGoBack() ? router.back() : router.dismissTo('/profile'))}
    >
      <AuthField
        label="Tên đăng nhập"
        autoComplete="username"
        nextRef={passwordRef}
        value={username}
        onChangeText={setUsername}
      />
      <AuthField
        label="Mật khẩu"
        password
        inputRef={passwordRef}
        autoComplete="current-password"
        returnKeyType="go"
        onSubmitEditing={onLogin}
        value={password}
        onChangeText={setPassword}
      />
    </AuthForm>
  );
}
