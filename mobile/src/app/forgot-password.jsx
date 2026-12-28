import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, BackHandler, Keyboard, Platform, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AuthField, Stars } from '../components/AuthForm';
import * as api from '../data/api';
import {
  cleanCode,
  emailError,
  formatCountdown,
  maskEmail,
  newPasswordError,
  passwordStrength,
} from '../services/passwordReset';

const cream = '#fff8e9';
const purple = '#7014b0';
const muted = '#645073';
const green = '#17734f';
const strengthColors = ['#e2cff0', '#ac203d', '#b7791f', green, green];

const steps = {
  email: { icon: 'help-circle-outline', title: 'Quên mật khẩu?' },
  code: { icon: 'mail-open-outline', title: 'Nhập mã xác nhận' },
  password: { icon: 'key-outline', title: 'Đặt mật khẩu mới' },
  done: { icon: 'checkmark-circle-outline', title: 'Đổi mật khẩu thành công!' },
};
const order = ['email', 'code', 'password'];

export default function ForgotPassword() {
  const { top, bottom } = useSafeAreaInsets();
  const [step, setStep] = useState('email');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [email, setEmail] = useState('');
  const [code, setCode] = useState('');
  const [resetToken, setResetToken] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [expiresAt, setExpiresAt] = useState(0);
  const [resendAt, setResendAt] = useState(0);
  const [now, setNow] = useState(0);

  const codeRef = useRef(null);
  const confirmRef = useRef(null);

  // Đồng hồ cho hạn của mã và nút gửi lại
  useEffect(() => {
    if (step !== 'code') return;
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [step]);

  function goTo(next) {
    setError('');
    setNotice('');
    setStep(next);
  }

  async function run(action) {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      await action();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  const sendCode = (again = false) =>
    run(async () => {
      const problem = emailError(email);
      if (problem) throw new Error(problem);
      Keyboard.dismiss();
      const sent = await api.requestPasswordReset(email.trim());
      const at = Date.now();
      setNow(at);
      setExpiresAt(at + sent.expiresIn * 1000);
      setResendAt(at + sent.resendAfter * 1000);
      setCode('');
      if (again) setNotice('Đã gửi lại mã. Hãy kiểm tra hộp thư (cả mục Spam).');
      else goTo('code');
    });

  const verifyCode = (value = code) =>
    run(async () => {
      if (value.length !== 6) throw new Error('Vui lòng nhập đủ 6 số.');
      Keyboard.dismiss();
      let result;
      try {
        result = await api.verifyPasswordReset(email.trim(), value);
      } catch (e) {
        // Sai mã thì xóa các ô và mở lại bàn phím để nhập lại
        setCode('');
        setTimeout(() => codeRef.current?.focus(), 0);
        throw e;
      }
      setResetToken(result.resetToken);
      goTo('password');
    });

  const savePassword = () =>
    run(async () => {
      const problem = newPasswordError(password, confirm);
      if (problem) throw new Error(problem);
      Keyboard.dismiss();
      await api.confirmPasswordReset(resetToken, password);
      setPassword('');
      setConfirm('');
      goTo('done');
    });

  function onCodeChange(text) {
    const value = cleanCode(text);
    setCode(value);
    setError('');
    if (value.length === 6) verifyCode(value);
  }

  function back() {
    if (step === 'code' || step === 'password') goTo('email');
    else if (router.canGoBack()) router.back();
    else router.replace('/login');
  }

  // Nút Back của Android: đang ở bước giữa thì lùi về bước nhập email như nút quay lại trên màn hình
  useEffect(() => {
    if (step !== 'code' && step !== 'password') return;
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      goTo('email');
      return true;
    });
    return () => sub.remove();
  }, [step]);

  const toLogin = () => (router.canGoBack() ? router.dismissTo('/login') : router.replace('/login'));

  const { icon, title } = steps[step];
  const done = step === 'done';
  const secondsLeft = Math.max(0, (expiresAt - now) / 1000);
  const resendIn = Math.max(0, Math.ceil((resendAt - now) / 1000));
  const strength = passwordStrength(password);

  return (
    <View style={{ flex: 1, backgroundColor: '#48065d' }}>
      <StatusBar style="light" />
      <ScrollView
        automaticallyAdjustKeyboardInsets
        keyboardShouldPersistTaps="handled"
        keyboardDismissMode="on-drag"
        showsVerticalScrollIndicator={false}
        contentContainerStyle={{ flexGrow: 1 }}
      >
        <LinearGradient colors={['#31043f', '#48065d']} style={{ height: top + 120 }}>
          <Stars />
          {done ? null : (
            <Pressable
              accessibilityLabel="Quay lại"
              accessibilityRole="button"
              style={[s.back, { top }]}
              onPress={back}
            >
              <Ionicons name="chevron-back" color={cream} size={27} />
            </Pressable>
          )}
        </LinearGradient>

        <View style={[s.sheet, { paddingBottom: Math.max(22, bottom + 10) }]}>
          <View style={[s.badge, done && { backgroundColor: '#e3f7ee' }]}>
            <Ionicons name={icon} size={44} color={done ? green : purple} />
          </View>
          <View style={s.form}>
            {done ? null : (
              <View
                style={s.steps}
                accessible
                accessibilityLabel={`Bước ${order.indexOf(step) + 1} trên 3`}
              >
                {order.map((name, i) => (
                  <View key={name} style={[s.dot, i <= order.indexOf(step) && { backgroundColor: purple }]} />
                ))}
              </View>
            )}
            <Text style={s.title} accessibilityRole="header">
              {title}
            </Text>

            {step === 'email' ? (
              <>
                <Text style={s.subtitle}>Nhập email bạn đã đăng ký, Yomii sẽ gửi mã xác nhận gồm 6 số.</Text>
                <AuthField
                  label="Email"
                  icon="mail-outline"
                  keyboardType="email-address"
                  autoComplete="email"
                  textContentType="emailAddress"
                  value={email}
                  onChangeText={setEmail}
                  onSubmitEditing={() => sendCode()}
                />
              </>
            ) : null}

            {step === 'code' ? (
              <>
                <Text style={s.subtitle}>
                  Mã đã được gửi tới <Text style={{ fontWeight: '800', color: '#241630' }}>{maskEmail(email)}</Text>
                </Text>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel="Ô nhập mã xác nhận"
                  onPress={() => codeRef.current?.focus()}
                  style={s.codeRow}
                >
                  {Array.from({ length: 6 }, (_, i) => (
                    <View
                      key={i}
                      style={[s.codeBox, i === Math.min(code.length, 5) && { borderColor: purple, borderWidth: 2 }]}
                    >
                      <Text style={s.codeDigit}>{code[i] ?? ''}</Text>
                    </View>
                  ))}
                  <TextInput
                    ref={codeRef}
                    autoFocus
                    value={code}
                    onChangeText={onCodeChange}
                    keyboardType="number-pad"
                    textContentType="oneTimeCode"
                    autoComplete={Platform.OS === 'android' ? 'sms-otp' : 'one-time-code'}
                    maxLength={6}
                    caretHidden
                    accessibilityLabel="Mã xác nhận 6 số"
                    style={s.hiddenInput}
                  />
                </Pressable>
                <Text style={s.hint}>
                  {secondsLeft > 0 ? (
                    <>
                      Mã hết hạn sau <Text style={s.link}>{formatCountdown(secondsLeft)}</Text>
                    </>
                  ) : (
                    'Mã đã hết hạn, hãy gửi lại mã mới.'
                  )}
                </Text>
              </>
            ) : null}

            {step === 'password' ? (
              <>
                <Text style={s.subtitle}>Mật khẩu mới cần ít nhất 8 ký tự và khác mật khẩu cũ.</Text>
                <View style={{ gap: 14 }}>
                  <View>
                    <AuthField
                      label="Mật khẩu mới"
                      password
                      autoFocus
                      autoComplete="new-password"
                      textContentType="newPassword"
                      nextRef={confirmRef}
                      value={password}
                      onChangeText={setPassword}
                    />
                    {password ? (
                      <View style={{ marginTop: 8 }}>
                        <View style={{ flexDirection: 'row', gap: 4 }}>
                          {[1, 2, 3, 4].map((n) => (
                            <View
                              key={n}
                              style={[s.bar, { backgroundColor: strengthColors[n <= strength.score ? strength.score : 0] }]}
                            />
                          ))}
                        </View>
                        <Text style={{ fontSize: 13, marginTop: 4, color: strengthColors[strength.score] }}>
                          Độ mạnh: {strength.label}
                        </Text>
                      </View>
                    ) : null}
                  </View>
                  <AuthField
                    label="Nhập lại mật khẩu mới"
                    password
                    inputRef={confirmRef}
                    autoComplete="new-password"
                    textContentType="newPassword"
                    value={confirm}
                    onChangeText={setConfirm}
                    onSubmitEditing={savePassword}
                  />
                </View>
                <View style={{ marginTop: 10, gap: 4 }}>
                  <Rule ok={password.length >= 8} text="Ít nhất 8 ký tự" />
                  <Rule ok={!!confirm && password === confirm} text="Hai mật khẩu khớp nhau" />
                </View>
              </>
            ) : null}

            {done ? (
              <>
                <Text style={s.subtitle}>Giờ bạn có thể đăng nhập bằng mật khẩu mới và tiếp tục đọc truyện.</Text>
                <View style={s.success}>
                  <Ionicons name="shield-checkmark-outline" size={20} color={green} />
                  <Text style={{ flex: 1, color: green, lineHeight: 20 }}>
                    Các thiết bị khác đã được đăng xuất để bảo vệ tài khoản.
                  </Text>
                </View>
              </>
            ) : null}

            {notice && !error ? (
              <Text accessibilityRole="alert" style={s.notice}>
                {notice}
              </Text>
            ) : null}
            {error ? (
              <Text accessibilityRole="alert" style={{ color: '#ac203d', marginTop: 12 }}>
                {error}
              </Text>
            ) : null}

            <Pressable
              accessibilityRole="button"
              disabled={busy}
              style={s.button}
              onPress={() =>
                step === 'email'
                  ? sendCode()
                  : step === 'code'
                    ? verifyCode()
                    : step === 'password'
                      ? savePassword()
                      : toLogin()
              }
            >
              {busy ? (
                <ActivityIndicator color="white" />
              ) : (
                <Text style={s.buttonText}>
                  {{ email: 'Gửi mã xác nhận', code: 'Xác nhận', password: 'Cập nhật mật khẩu', done: 'Về trang đăng nhập' }[step]}
                </Text>
              )}
            </Pressable>

            {step === 'email' ? (
              <Pressable accessibilityRole="link" style={s.footer} onPress={toLogin}>
                <Text style={{ fontSize: 16, color: '#241630' }}>
                  Nhớ ra rồi? <Text style={s.link}>Đăng nhập</Text>
                </Text>
              </Pressable>
            ) : null}
            {step === 'code' ? (
              <Pressable
                accessibilityRole="button"
                disabled={busy || resendIn > 0}
                style={s.footer}
                onPress={() => sendCode(true)}
              >
                <Text style={{ fontSize: 15, color: muted }}>
                  Chưa nhận được mã?{' '}
                  <Text style={[s.link, resendIn > 0 && { color: '#a98bbf' }]}>
                    {resendIn > 0 ? `Gửi lại (${resendIn}s)` : 'Gửi lại'}
                  </Text>
                </Text>
              </Pressable>
            ) : null}
          </View>
        </View>
      </ScrollView>
    </View>
  );
}

function Rule({ ok, text }) {
  return (
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
      <Ionicons name={ok ? 'checkmark-circle' : 'ellipse-outline'} size={16} color={ok ? green : '#a98bbf'} />
      <Text style={{ fontSize: 13, color: ok ? green : muted }}>{text}</Text>
    </View>
  );
}

const s = StyleSheet.create({
  back: { position: 'absolute', left: 6, width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  sheet: {
    flexGrow: 1,
    backgroundColor: cream,
    borderTopLeftRadius: 40,
    borderTopRightRadius: 40,
    marginTop: -36,
    alignItems: 'center',
    paddingHorizontal: 22,
  },
  badge: {
    width: 92,
    height: 92,
    borderRadius: 46,
    marginTop: -46,
    backgroundColor: '#f0e2ff',
    borderWidth: 4,
    borderColor: cream,
    alignItems: 'center',
    justifyContent: 'center',
  },
  form: { width: '100%', maxWidth: 440 },
  steps: { flexDirection: 'row', gap: 6, justifyContent: 'center', marginTop: 14 },
  dot: { width: 26, height: 5, borderRadius: 3, backgroundColor: '#e2cff0' },
  title: { fontSize: 30, fontWeight: '900', color: '#160f1a', textAlign: 'center', marginTop: 12, marginBottom: 8 },
  subtitle: { fontSize: 15, color: muted, textAlign: 'center', lineHeight: 22, marginBottom: 20 },
  codeRow: { flexDirection: 'row', justifyContent: 'center', gap: 8 },
  codeBox: {
    width: 46,
    height: 56,
    borderRadius: 12,
    borderWidth: 1.2,
    borderColor: '#a35acf',
    backgroundColor: 'white',
    alignItems: 'center',
    justifyContent: 'center',
  },
  codeDigit: { fontSize: 24, fontWeight: '900', color: '#241630' },
  hiddenInput: { ...StyleSheet.absoluteFillObject, opacity: 0, color: 'transparent' },
  hint: { fontSize: 14, color: muted, textAlign: 'center', marginTop: 12 },
  bar: { flex: 1, height: 5, borderRadius: 3 },
  success: {
    flexDirection: 'row',
    gap: 10,
    backgroundColor: '#e3f7ee',
    padding: 12,
    borderRadius: 12,
    alignItems: 'center',
  },
  notice: { color: green, backgroundColor: '#e3f7ee', padding: 12, borderRadius: 12, marginTop: 12 },
  button: {
    minHeight: 52,
    borderRadius: 13,
    backgroundColor: purple,
    justifyContent: 'center',
    alignItems: 'center',
    marginTop: 22,
  },
  buttonText: { color: 'white', fontSize: 19, fontWeight: '900' },
  link: { color: purple, fontSize: 16, fontWeight: '800' },
  footer: { alignSelf: 'center', minHeight: 48, justifyContent: 'center', paddingTop: 14 },
});
