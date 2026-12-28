import { Tabs } from 'expo-router/js-tabs';

import FloatingTabBar from '../../components/FloatingTabBar';
import { useTheme } from '../../hooks/useTheme';

// Menu dưới: mỗi Tabs.Screen là một file trong thư mục (tabs). Thanh tab nổi nằm đè lên nội dung,
// nên các màn hình chừa khoảng dưới bằng useTabBarSpace().
export default function TabsLayout() {
  const t = useTheme();
  return (
    <Tabs
      tabBar={(props) => <FloatingTabBar {...props} />}
      screenOptions={{
        headerTintColor: t.fg('#7c16e0'),
        sceneStyle: { backgroundColor: t.bg('#f6f7fb') },

        gestureEnabled: true,
        fullScreenGestureEnabled: true,
      }}>
      <Tabs.Screen name="index" options={{ headerShown: false, title: 'Trang chủ' }} />
      <Tabs.Screen name="search" options={{ headerShown: false, title: 'Khám phá' }} />
      <Tabs.Screen name="library" options={{ headerShown: false, title: 'Tủ truyện' }} />
      <Tabs.Screen name="profile" options={{ headerShown: false, title: 'Cá nhân' }} />
    </Tabs>
  );
}
