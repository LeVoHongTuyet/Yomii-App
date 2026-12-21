import Ionicons from '@expo/vector-icons/Ionicons';
import { Tabs } from 'expo-router/js-tabs';

// Menu dưới: mỗi Tabs.Screen là một file trong thư mục (tabs)
const icon = (name) =>
  function TabIcon({ color, size, focused }) {
    return <Ionicons name={focused ? name : `${name}-outline`} color={color} size={size} />;
  };

export default function TabsLayout() {
  return (
    <Tabs
      screenOptions={{
        headerTintColor: '#7c16e0',
        tabBarActiveTintColor: '#9100cf',
        tabBarInactiveTintColor: '#18131b',
        tabBarLabelStyle: { fontSize: 12, fontWeight: '600' },
        sceneStyle: { backgroundColor: '#f6f7fb' },

        gestureEnabled: true,
        fullScreenGestureEnabled: true,
      }}>
      <Tabs.Screen name="index" options={{ headerShown: false, title: 'Trang chủ', tabBarIcon: icon('home') }} />
      <Tabs.Screen name="search" options={{ title: 'Khám phá', tabBarIcon: icon('compass') }} />
      <Tabs.Screen name="library" options={{ headerShown: false, title: 'Tủ truyện', tabBarIcon: icon('library') }} />
      <Tabs.Screen name="profile" options={{ headerShown: false, title: 'Cá nhân', tabBarIcon: icon('person') }} />
    </Tabs>
  );
}
