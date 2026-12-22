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
          statusBarStyle: 'dark',
          contentStyle: { backgroundColor: '#f6f7fb' },
        }}
      >
        <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
        <Stack.Screen name="quick-search" options={{ headerShown: false, animation: 'none' }} />
        <Stack.Screen name="category/[id]" options={{ title: 'Thể loại', animation: 'none' }} />
        <Stack.Screen name="login" options={{ title: 'Đăng nhập', headerShown: false, statusBarStyle: 'light' }} />
        <Stack.Screen name="register" options={{ title: 'Đăng ký', headerShown: false, statusBarStyle: 'light' }} />
        <Stack.Screen name="story/[id]" options={{ headerShown: false }} />
        <Stack.Screen
          name="chapter/[id]"
          options={({ route }) => {
            // Chọn header ngay khi mở màn hình, trước khi API trả nội dung chương.
            const comic = route.params?.type === 'COMIC';
            return {
              title: 'Đọc truyện',
              headerShown: comic,
              animation: comic ? 'default' : 'none',
              contentStyle: { backgroundColor: comic ? '#f6f7fb' : '#fff9f5' },
            };
          }}
        />
      </Stack>
    </AuthProvider>
  );
}
