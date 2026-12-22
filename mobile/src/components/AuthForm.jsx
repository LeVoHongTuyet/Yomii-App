import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router } from 'expo-router';
import { useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Image,
  Pressable,
  ScrollView,
  StyleSheet,
  TextInput,
  View,
  useWindowDimensions,
} from 'react-native';
import Text from './ThemedText';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { c as tc, themed } from '../hooks/useTheme';

const cream = '#fff8e9';
const headerBottom = '#48065d';
const purple = '#7014b0';
const muted = '#645073';

function Stars() {
  return (
    <View pointerEvents="none" style={StyleSheet.absoluteFill}>
      {[
        [10, 39, 18, cream],
        [15, 74, 22, '#c88aff'],
        [88, 26, 21, '#c88aff'],
        [82, 60, 20, cream],
      ].map(([x, y, size, color]) => (
        <Ionicons
          key={x}
          name="star"
          size={size}
          color={color}
          style={{
            position: 'absolute',
            left: x + '%',
            top: y + '%',
            transform: [{ rotate: x < 50 ? '-14deg' : '12deg' }],
          }}
        />
      ))}
      {[false, true].map((bottom) => (
        <View
          key={String(bottom)}
          style={{
            position: 'absolute',
            ...(bottom ? { bottom: 0, right: 0, transform: [{ rotate: '180deg' }] } : { left: 0, top: 0 }),
          }}
        >
          {Array.from({ length: 10 }, (_, i) => (
            <View key={i} style={{ flexDirection: 'row', height: 8 }}>
              {Array.from({ length: 14 - i }, (_, j) => (
                <View
                  key={j}
                  style={{
                    margin: 2,
                    width: 4,
                    height: 4,
                    borderRadius: 2,
                    backgroundColor: '#be6aff',
                    opacity: (15 - i - j) / 20,
                  }}
                />
              ))}
            </View>
          ))}
        </View>
      ))}
    </View>
  );
}

export function AuthField({ label, icon = 'person-outline', password = false, inputRef, nextRef, ...props }) {
  const [visible, setVisible] = useState(false);
  return (
    <View style={s.field}>
      <Ionicons name={password ? 'lock-closed-outline' : icon} size={22} color={tc(muted)} />
      <TextInput
        ref={inputRef}
        returnKeyType={nextRef ? 'next' : 'go'}
        submitBehavior={nextRef ? 'submit' : 'blurAndSubmit'}
        onSubmitEditing={() => nextRef?.current?.focus()}
        accessibilityLabel={label}
        placeholder={label}
        placeholderTextColor={tc(muted)}
        autoCapitalize="none"
        autoCorrect={false}
        secureTextEntry={password && !visible}
        style={s.input}
        {...props}
      />
      {password ? (
        <Pressable
          accessibilityRole="button"
          style={{ width: 48, height: 48, marginRight: -12, alignItems: 'center', justifyContent: 'center' }}
          accessibilityLabel={(visible ? 'Ẩn ' : 'Hiện ') + label.toLowerCase()}
          onPress={() => setVisible((v) => !v)}
        >
          <Ionicons name={visible ? 'eye-outline' : 'eye-off-outline'} size={23} color={tc(muted)} />
        </Pressable>
      ) : null}
    </View>
  );
}

// heading/submitLabel/plain dùng cho màn quên mật khẩu: tiêu đề riêng, ẩn các nút đăng nhập khác
export default function AuthForm({ children, registering = false, busy, error, notice, onSubmit,
  heading, submitLabel, plain = false, below = null }) {
  const title = heading ?? (registering ? 'Đăng ký' : 'Đăng nhập');
  const { top, bottom } = useSafeAreaInsets();
  const { width, height } = useWindowDimensions();
  const size = Math.round(
    Math.min(width * 0.72, Math.max(172, (height - top - bottom) * (registering ? 0.29 : 0.37)), 320),
  );
  const overlap = Math.round(size * 0.17);

  return (
    <View style={{ flex: 1, backgroundColor: headerBottom }}>
      <ScrollView
        automaticallyAdjustKeyboardInsets
        keyboardShouldPersistTaps="handled"
        keyboardDismissMode="on-drag"
        showsVerticalScrollIndicator={false}
        contentContainerStyle={{ flexGrow: 1 }}
      >
        <LinearGradient
          colors={['#31043f', headerBottom]}
          style={{ height: top + size + 8 - overlap, alignItems: 'center' }}
        >
          <Stars />
          <Pressable
            accessibilityLabel="Quay lại"
            accessibilityRole="button"
            style={{
              position: 'absolute',
              left: 6,
              top,
              width: 48,
              height: 48,
              alignItems: 'center',
              justifyContent: 'center',
            }}
            onPress={() => (router.canGoBack() ? router.back() : router.replace('/profile'))}
          >
            <Ionicons name="chevron-back" color={cream} size={27} />
          </Pressable>
        </LinearGradient>
        <View style={[s.sheet, { paddingBottom: Math.max(22, bottom + 10) }]}>
          <Image
            source={require('../../assets/yomii.png')}
            accessibilityLabel="Yomii"
            resizeMode="contain"
            style={{ width: size, height: size, marginTop: overlap - size }}
          />
          <View style={s.form}>
            <Text style={s.title}>{title}</Text>
            {notice && !error ? (
              <Text
                accessibilityRole="alert"
                style={{ color: tc('#17734f'), backgroundColor: tc('#e3f7ee'), padding: 12, borderRadius: 12, marginBottom: 14 }}
              >
                {notice}
              </Text>
            ) : null}
            <View style={{ gap: 14 }}>{children}</View>
            {error ? (
              <Text accessibilityRole="alert" style={{ color: tc('#ac203d'), marginTop: 10 }}>
                {error}
              </Text>
            ) : null}

            {registering || plain ? (
              <View style={{ height: 18 }} />
            ) : (
              <Pressable
                accessibilityRole="button"
                style={{ alignSelf: 'flex-end', paddingVertical: 15 }}
                onPress={() => router.push('/forgot-password')}
              >
                <Text style={s.link}>Quên mật khẩu?</Text>
              </Pressable>
            )}
            <Pressable
              accessibilityRole="button"
              disabled={busy}
              onPress={onSubmit}
              style={[s.button, s.primaryButton]}
            >
              {busy ? (
                <ActivityIndicator color="white" />
              ) : (
                <Text style={{ color: 'white', fontSize: 21, fontWeight: '900' }}>{submitLabel ?? title}</Text>
              )}
            </Pressable>
            {below}
            {plain ? null : (<>
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: 16, marginVertical: 17 }}>
              <View style={s.line} />
              <Text style={{ color: tc(muted), fontSize: 16 }}>hoặc</Text>
              <View style={s.line} />
            </View>
            <Pressable
              accessibilityRole="button"
              style={[s.button, { backgroundColor: tc('#ffffff'), borderWidth: 1.2, borderColor: tc(purple) }]}
              onPress={() =>
                Alert.alert(
                  'Đăng nhập với Google',
                  'Yomii chưa hỗ trợ Google. Bạn có thể đăng nhập bằng tên đăng nhập và mật khẩu.',
                )
              }
            >
              <Image
                source={require('../../assets/google-g.png')}
                style={{ width: 24, height: 24 }}
                resizeMode="contain"
              />
              <Text style={{ fontSize: 17, fontWeight: '800', color: tc('#251937') }}>Tiếp tục với Google</Text>
            </Pressable>
            <Pressable
              accessibilityRole="link"
              style={{ alignSelf: 'center', minHeight: 48, paddingTop: 18, paddingBottom: 8 }}
              onPress={() => (registering ? router.dismissTo('/login') : router.push('/register'))}
            >
              <Text style={{ fontSize: 16, color: tc('#251937') }}>
                {registering ? 'Đã có tài khoản? ' : 'Chưa có tài khoản? '}
                <Text style={s.link}>{registering ? 'Đăng nhập' : 'Đăng ký'}</Text>
              </Text>
            </Pressable>
            </>)}
          </View>
        </View>
      </ScrollView>
    </View>
  );
}
const s = themed(() => StyleSheet.create({
  sheet: {
    flexGrow: 1,
    backgroundColor: tc(cream),
    borderTopLeftRadius: 40,
    borderTopRightRadius: 40,
    alignItems: 'center',
    paddingHorizontal: 22,
  },
  form: { width: '100%', maxWidth: 440 },
  title: {
    fontSize: 37,
    fontWeight: '900',
    color: tc('#160f1a'),
    textAlign: 'center',
    marginTop: 6,
    marginBottom: 20,
  },
  field: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 13,
    backgroundColor: tc('#ffffff'),
    borderColor: tc('#a35acf'),
    borderWidth: 1.2,
    borderRadius: 13,
    paddingHorizontal: 15,
    minHeight: 50,
  },
  input: { flex: 1, fontSize: 16, minHeight: 48, color: tc('#241630'), paddingVertical: 10 },
  link: { color: tc(purple), fontSize: 16, fontWeight: '800' },
  primaryButton: { backgroundColor: tc(purple), width: '100%' },
  button: {
    minHeight: 52,
    borderRadius: 13,
    flexDirection: 'row',
    gap: 12,
    justifyContent: 'center',
    alignItems: 'center',
  },
  line: { flex: 1, height: 1, backgroundColor: tc('#ab74bf') },
}));
