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
        tabBarActiveTintColor: '#7c16e0',
        tabBarInactiveTintColor: '#6b7080',
        sceneStyle: { backgroundColor: '#f6f7fb' },
      }}>
      <Tabs.Screen name="index" options={{ title: 'Yomii', tabBarLabel: 'Trang chủ', tabBarIcon: icon('home') }} />
      <Tabs.Screen name="search" options={{ title: 'Tìm truyện', tabBarLabel: 'Tìm kiếm', tabBarIcon: icon('search') }} />
      <Tabs.Screen name="profile" options={{ title: 'Tài khoản', tabBarIcon: icon('person') }} />
    </Tabs>
  );
}
