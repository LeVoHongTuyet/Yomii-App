import { router } from 'expo-router';
import { useEffect, useRef, useState } from 'react';
import { Alert, Keyboard, Pressable, View } from 'react-native';
import Text from '../components/ThemedText';
import AuthForm, { AuthField } from '../components/AuthForm';
import { forgotPassword } from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useSubmit } from '../hooks/useSubmit';
import { checkResetCode, checkResetEmail } from '../services/passwordReset';
import { c as tc } from '../hooks/useTheme';

const purple = '#7014b0';

// Quên mật khẩu (F9): bước 1 nhập email để nhận mã, bước 2 nhập mã và mật khẩu mới.
export default function ForgotPassword() {
  const { resetPassword } = useAuth();
  const { busy, error, submit } = useSubmit();
  const [email, setEmail] = useState('');
  const [sentTo, setSentTo] = useState('');
  const [code, setCode] = useState('');
  const [password, setPassword] = useState('');
  const [again, setAgain] = useState('');
  const [wait, setWait] = useState(0);
  const passwordRef = useRef(null);
  const againRef = useRef(null);

  useEffect(() => {
    if (!wait) return;
    const timer = setTimeout(() => setWait((w) => w - 1), 1000);
    return () => clearTimeout(timer);
  }, [wait]);

  const send = (target) =>
    submit(async () => {
      const address = checkResetEmail(target);
      Keyboard.dismiss();
      const result = await forgotPassword(address);
      setSentTo(address);
      setWait(result?.resendSeconds ?? 60);
    });

  const reset = () =>
    submit(async () => {
      checkResetCode(code, password, again);
      Keyboard.dismiss();
      await resetPassword(sentTo, code.trim(), password);
      Alert.alert('Đã đặt lại mật khẩu', 'Bạn đã được đăng nhập bằng mật khẩu mới.');
      router.dismissTo('/profile');
    });

  if (!sentTo) {
    return (
      <AuthForm plain heading="Quên mật khẩu" submitLabel="Gửi mã" busy={busy} error={error}
        notice="Nhập email đã dùng khi đăng ký, Yomii sẽ gửi mã gồm 6 số để bạn đặt mật khẩu mới."
        onSubmit={() => send(email)}>
        <AuthField label="Email" icon="mail-outline" keyboardType="email-address" autoComplete="email"
          textContentType="emailAddress" returnKeyType="go" onSubmitEditing={() => send(email)}
          value={email} onChangeText={setEmail} />
      </AuthForm>
    );
  }

  return (
    <AuthForm plain heading="Đặt lại mật khẩu" submitLabel="Đặt lại mật khẩu" busy={busy} error={error}
      notice={'Nếu ' + sentTo + ' đã đăng ký, mã gồm 6 số đã được gửi tới email này. Mã dùng được trong 15 phút.'}
      onSubmit={reset}
      below={
        <View style={{ flexDirection: 'row', justifyContent: 'space-between', marginTop: 8 }}>
          <Pressable accessibilityRole="button" style={{ minHeight: 48, justifyContent: 'center' }}
            onPress={() => { setSentTo(''); setCode(''); }}>
            <Text style={{ color: tc(purple), fontWeight: '700' }}>Đổi email</Text>
          </Pressable>
          <Pressable accessibilityRole="button" disabled={wait > 0 || busy}
            accessibilityState={{ disabled: wait > 0 || busy }}
            style={{ minHeight: 48, justifyContent: 'center' }} onPress={() => send(sentTo)}>
            <Text style={{ color: wait > 0 ? tc('#9a8aa6') : tc(purple), fontWeight: '700' }}>
              {wait > 0 ? 'Gửi lại mã sau ' + wait + ' giây' : 'Gửi lại mã'}
            </Text>
          </Pressable>
        </View>
      }>
      <AuthField label="Mã gồm 6 số" icon="keypad-outline" keyboardType="number-pad" maxLength={6}
        autoComplete="one-time-code" textContentType="oneTimeCode" nextRef={passwordRef}
        value={code} onChangeText={(text) => setCode(text.replace(/\D/g, ''))} />
      <AuthField label="Mật khẩu mới" password inputRef={passwordRef} nextRef={againRef}
        autoComplete="new-password" value={password} onChangeText={setPassword} />
      <AuthField label="Nhập lại mật khẩu mới" password inputRef={againRef} autoComplete="new-password"
        returnKeyType="go" onSubmitEditing={reset} value={again} onChangeText={setAgain} />
    </AuthForm>
  );
}
