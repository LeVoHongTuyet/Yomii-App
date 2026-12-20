import { Stack } from 'expo-router';

import { AuthProvider } from '../hooks/useAuth';
import '../global.css';

export default function Layout() {
  return (
    <AuthProvider>
      <Stack
        screenOptions={{
          headerBackButtonDisplayMode: 'minimal',
          gestureEnabled: true,
          fullScreenGestureEnabled: true,
          headerTintColor: '#7c16e0',
          contentStyle: { backgroundColor: '#f6f7fb' },
        }}
      >
        <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
        <Stack.Screen name="quick-search" options={{ headerShown: false, animation: 'none' }} />
        <Stack.Screen name="category/[id]" options={{ title: 'Thể loại', animation: 'none' }} />
        <Stack.Screen name="login" options={{ title: 'Đăng nhập', headerShown: false }} />
        <Stack.Screen name="register" options={{ title: 'Đăng ký', headerShown: false }} />
        <Stack.Screen name="story/[id]" options={{ title: 'Chi tiết truyện' }} />
        <Stack.Screen name="chapter/[id]" options={{ title: 'Đọc truyện' }} />
      </Stack>
    </AuthProvider>
  );
}
