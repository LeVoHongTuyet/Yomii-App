import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';

import { AuthProvider } from '../hooks/useAuth';
import { ThemeProvider, useTheme } from '../hooks/useTheme';
import '../global.css';

export default function Layout() {
  return (
    <ThemeProvider>
      <AuthProvider>
        <AppStack />
      </AuthProvider>
    </ThemeProvider>
  );
}

function AppStack() {
  const t = useTheme();
  return (
    <>
      <StatusBar style={t.dark ? 'light' : 'dark'} />
      <Stack
        screenOptions={{
          headerBackButtonDisplayMode: 'minimal',
          gestureEnabled: true,
          fullScreenGestureEnabled: true,
          headerTintColor: t.fg('#7c16e0'),
          headerStyle: { backgroundColor: t.bg('#ffffff') },
          headerTitleStyle: { color: t.fg('#18131b') },
          contentStyle: { backgroundColor: t.bg('#f6f7fb') },
        }}
      >
        <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
        <Stack.Screen name="quick-search" options={{ headerShown: false, animation: 'none' }} />
        <Stack.Screen name="category/[id]" options={{ title: 'Thể loại', animation: 'none' }} />
        <Stack.Screen name="login" options={{ title: 'Đăng nhập', headerShown: false }} />
        <Stack.Screen name="register" options={{ title: 'Đăng ký', headerShown: false }} />
        <Stack.Screen name="forgot-password" options={{ title: 'Quên mật khẩu', headerShown: false }} />
        <Stack.Screen name="story/[id]" options={{ headerShown: false }} />
        <Stack.Screen name="top-up" options={{ headerShown: false }} />
        <Stack.Screen name="top-up-success" options={{ headerShown: false, gestureEnabled: false, animation: 'fade' }} />
        <Stack.Screen name="notifications" options={{ title: 'Thông báo' }} />
        <Stack.Screen name="comments/[id]" options={{ title: 'Bình luận', contentStyle: { backgroundColor: t.bg('#fffcf8') } }} />
        <Stack.Screen
          name="chapter/[id]"
          options={({ route }) => {
            // Chọn header ngay khi mở màn hình, trước khi API trả nội dung chương.
            const comic = route.params?.type === 'COMIC';
            return {
              title: 'Đọc truyện',
              headerShown: comic,
              animation: comic ? 'default' : 'none',
              contentStyle: { backgroundColor: t.bg(comic ? '#f6f7fb' : '#fff9f5') },
            };
          }}
        />
      </Stack>
    </>
  );
}
