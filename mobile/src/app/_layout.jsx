import { Stack } from 'expo-router';

import { AuthProvider } from '../hooks/useAuth';
import '../global.css';

export default function Layout() {
  return (
    <AuthProvider>
      <Stack screenOptions={{ headerTintColor: '#7c16e0', contentStyle: { backgroundColor: '#f6f7fb' } }}>
        <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
        <Stack.Screen name="login" options={{ title: 'Đăng nhập' }} />
        <Stack.Screen name="register" options={{ title: 'Đăng ký' }} />
        <Stack.Screen name="story/[id]" options={{ title: 'Chi tiết truyện' }} />
        <Stack.Screen name="chapter/[id]" options={{ title: 'Đọc truyện' }} />
      </Stack>
    </AuthProvider>
  );
}
