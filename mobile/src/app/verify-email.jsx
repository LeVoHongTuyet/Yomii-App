import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Keyboard, Pressable, ScrollView, TextInput, View } from 'react-native';
import Status from '../components/Status';
import Text from '../components/ThemedText';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { cleanCode } from '../services/emailVerify';

const ink = '#3f0b52';
const purple = '#8200d9';

// Xác minh email: gửi mã 6 số tới email đăng ký rồi nhập mã
export default function VerifyEmail() {
  const { authed, markEmailVerified } = useAuth();
  const load = useCallback(() => authed(api.getEmailState), [authed]);
  const { data, error, loading, reload } = useLoad(load);
  const [code, setCode] = useState('');
  const [sentTo, setSentTo] = useState('');
  const [busy, setBusy] = useState('');
  const [message, setMessage] = useState('');
  const [failed, setFailed] = useState(false);
  const [done, setDone] = useState(false);

  if (!data) return (<><Stack.Screen options={{ title: 'Xác minh email' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);
  const verified = done || data.verified;

  async function send() {
    setBusy('send');
    setMessage('');
    try {
      const result = await authed(api.sendEmailCode);
      setSentTo(result.email);
      setFailed(false);
      setMessage(`Đã gửi mã tới ${result.email}. Mã dùng được trong 30 phút, nhớ xem cả mục Spam.`);
    } catch (e) {
      setFailed(true);
      setMessage(e.message);
    } finally {
      setBusy('');
    }
  }

  async function confirm() {
    if (code.length !== 6) return;
    Keyboard.dismiss();
    setBusy('verify');
    setMessage('');
    try {
      await authed(api.verifyEmailCode, code);
      await markEmailVerified();
      setDone(true);
    } catch (e) {
      setFailed(true);
      setMessage(e.message);
    } finally {
      setBusy('');
    }
  }

  return (
    <ScrollView style={{ flex: 1, backgroundColor: tc('#fffcf8') }} contentContainerStyle={{ padding: 20, gap: 14 }} keyboardShouldPersistTaps="handled">
      <Stack.Screen options={{ title: 'Xác minh email' }} />
      <View style={{ alignItems: 'center', gap: 8, paddingVertical: 10 }}>
        <View style={{ width: 72, height: 72, borderRadius: 36, alignItems: 'center', justifyContent: 'center', backgroundColor: tc(verified ? '#dff5e6' : '#f2e2f5') }}>
          <Ionicons name={verified ? 'checkmark-circle' : 'mail-unread-outline'} size={38} color={tc(verified ? '#1f8a4c' : purple)} />
        </View>
        <Text style={{ fontSize: 20, fontWeight: '900', color: tc(ink) }}>{verified ? 'Email đã xác minh' : 'Xác minh email của bạn'}</Text>
        <Text style={{ color: tc('#6b6472'), textAlign: 'center' }}>{data.email}</Text>
      </View>

      {verified ? (
        <>
          <Text style={{ color: tc('#4b4453'), textAlign: 'center', lineHeight: 21 }}>
            Bạn đã có thể điểm danh, làm nhiệm vụ, nhập mã quà tặng và đăng ký làm tác giả.
          </Text>
          <Pressable accessibilityRole="button" onPress={() => router.back()}
            style={{ minHeight: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center', backgroundColor: tc(purple) }}>
            <Text style={{ color: '#fff', fontWeight: '800' }}>Xong</Text>
          </Pressable>
        </>
      ) : (
        <>
          <Text style={{ color: tc('#4b4453'), lineHeight: 21 }}>
            {data.required
              ? 'Tài khoản mới cần xác minh email trước khi nhận xu miễn phí (điểm danh, nhiệm vụ, mã quà tặng) và đăng truyện.'
              : 'Xác minh để chắc chắn bạn nhận được email khi quên mật khẩu.'}
          </Text>
          <Pressable accessibilityRole="button" disabled={!!busy} onPress={send}
            style={{ minHeight: 46, borderRadius: 23, borderWidth: 1.5, borderColor: tc('#dcc6ea'), flexDirection: 'row', gap: 8,
              alignItems: 'center', justifyContent: 'center', opacity: busy ? 0.6 : 1 }}>
            {busy === 'send' ? <ActivityIndicator color={tc(purple)} /> : <Ionicons name="send-outline" size={17} color={tc(purple)} />}
            <Text style={{ color: tc(purple), fontWeight: '800' }}>{sentTo ? 'Gửi lại mã' : 'Gửi mã tới email'}</Text>
          </Pressable>
          <Text style={{ color: tc('#85627c'), fontSize: 13 }}>Lúc đăng ký Yomii đã gửi một mã, bạn có thể nhập luôn nếu đã nhận.</Text>
          <TextInput accessibilityLabel="Mã xác minh 6 số" value={code} onChangeText={(t) => setCode(cleanCode(t))}
            keyboardType="number-pad" textContentType="oneTimeCode" autoComplete="one-time-code" maxLength={6}
            placeholder="••••••" placeholderTextColor={tc('#c7b3c4')} editable={!busy}
            style={{ height: 60, borderRadius: 16, borderWidth: 1, borderColor: tc('#e4cdde'), backgroundColor: tc('#fff'),
              textAlign: 'center', fontSize: 28, letterSpacing: 10, fontWeight: '800', color: tc(ink) }} />
          {message ? <Text accessibilityLiveRegion="polite" style={{ color: tc(failed ? '#9f2340' : '#1f6b3a') }}>{message}</Text> : null}
          <Pressable accessibilityRole="button" disabled={!!busy || code.length !== 6} onPress={confirm}
            style={{ minHeight: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center',
              backgroundColor: busy || code.length !== 6 ? tc('#b9a5c2') : tc(purple) }}>
            <Text style={{ color: '#fff', fontWeight: '800' }}>{busy === 'verify' ? 'Đang kiểm tra…' : 'Xác minh'}</Text>
          </Pressable>
        </>
      )}
    </ScrollView>
  );
}
