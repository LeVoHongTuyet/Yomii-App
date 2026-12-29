import * as Google from 'expo-auth-session/providers/google';
import { router } from 'expo-router';
import * as WebBrowser from 'expo-web-browser';
import { useState } from 'react';
import { ActivityIndicator, Alert, Image, Platform, Pressable, View } from 'react-native';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';
import Text from './ThemedText';

WebBrowser.maybeCompleteAuthSession();

// Client ID OAuth lấy từ Google Cloud Console, đặt trong mobile/.env (xem .env.example).
// Thiếu client ID cho nền tảng đang chạy thì nút Google tự ẩn.
const ids = {
  webClientId: process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID || undefined,
  androidClientId: process.env.EXPO_PUBLIC_GOOGLE_ANDROID_CLIENT_ID || undefined,
  iosClientId: process.env.EXPO_PUBLIC_GOOGLE_IOS_CLIENT_ID || undefined,
};

export const googleConfigured = Platform.select({
  android: !!ids.androidClientId,
  ios: !!ids.iosClientId,
  default: !!ids.webClientId,
});

export default function GoogleButton({ style, onSignedIn }) {
  if (!googleConfigured) return null;
  return <GoogleSignIn style={style} onSignedIn={onSignedIn} />;
}

function GoogleSignIn({ style, onSignedIn }) {
  const { loginWithGoogle } = useAuth();
  const [request, , promptAsync] = Google.useIdTokenAuthRequest(ids);
  const [busy, setBusy] = useState(false);

  async function start() {
    if (busy || !request) return;
    setBusy(true);
    try {
      const result = await promptAsync();
      if (result.type !== 'success') return;
      const idToken = result.params?.id_token || result.authentication?.idToken;
      if (!idToken) throw new Error('Google không trả về thông tin đăng nhập. Bạn thử lại nhé.');
      await loginWithGoogle(idToken);
      if (onSignedIn) onSignedIn();
      else router.dismissTo('/profile');
    } catch (e) {
      Alert.alert('Chưa đăng nhập được bằng Google', e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Pressable accessibilityRole="button" accessibilityState={{ busy, disabled: !request }} disabled={busy || !request}
      onPress={start} style={[style, { opacity: request ? 1 : 0.6 }]}>
      {busy ? <ActivityIndicator color={tc('#7019bc')} /> : (
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
          <Image source={require('../../assets/google-g.png')} style={{ width: 24, height: 24 }} resizeMode="contain" />
          <Text style={{ fontSize: 17, fontWeight: '800', color: tc('#251937') }}>Tiếp tục với Google</Text>
        </View>
      )}
    </Pressable>
  );
}
