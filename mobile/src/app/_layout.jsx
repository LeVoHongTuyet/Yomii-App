import { Stack } from 'expo-router';

import { AuthProvider } from '../hooks/useAuth';
import { ChapterNotificationsProvider } from '../hooks/useChapterNotifications';
import '../global.css';
import { c as tc, ThemeProvider, useTheme } from '../hooks/useTheme';

export default function Layout() {
  return (
    <ThemeProvider>
      <AuthProvider>
        <ChapterNotificationsProvider>
          <Screens />
        </ChapterNotificationsProvider>
      </AuthProvider>
    </ThemeProvider>
  );
}

// Đổi sáng/tối thì dựng lại toàn bộ màn hình (key) để mọi màu tính lại theo giao diện mới
function Screens() {
  const { dark } = useTheme();
  return (
      <Stack
        key={dark ? 'dark' : 'light'}
        screenOptions={{
          headerBackButtonDisplayMode: 'minimal',
          gestureEnabled: true,
          fullScreenGestureEnabled: true,
          headerTintColor: tc('#7c16e0'),
          statusBarStyle: dark ? 'light' : 'dark',
          headerStyle: { backgroundColor: tc('#ffffff') },
          headerTitleStyle: { color: tc('#18131b') },
          contentStyle: { backgroundColor: tc('#f6f7fb') },
        }}
      >
        <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
        <Stack.Screen name="quick-search" options={{ headerShown: false, animation: 'none' }} />
        <Stack.Screen name="ai-search" options={{ title: 'Tìm bằng mô tả' }} />
        <Stack.Screen name="category/[id]" options={{ title: 'Thể loại', animation: 'none' }} />
        <Stack.Screen name="login" options={{ title: 'Đăng nhập', headerShown: false, statusBarStyle: 'light' }} />
        <Stack.Screen name="register" options={{ title: 'Đăng ký', headerShown: false, statusBarStyle: 'light' }} />
        <Stack.Screen name="forgot-password" options={{ title: 'Quên mật khẩu', headerShown: false, statusBarStyle: 'light' }} />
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
              contentStyle: { backgroundColor: comic ? tc('#f6f7fb') : tc('#fff9f5') },
            };
          }}
        />
      </Stack>
  );
}
