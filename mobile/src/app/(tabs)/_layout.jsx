import Ionicons from '@expo/vector-icons/Ionicons';
import { Tabs } from 'expo-router/js-tabs';
import { c as tc } from '../../hooks/useTheme';

// Menu dưới: mỗi Tabs.Screen là một file trong thư mục (tabs)
const icon = (name) =>
  function TabIcon({ color, size, focused }) {
    return <Ionicons name={focused ? name : `${name}-outline`} color={color} size={size} />;
  };

export default function TabsLayout() {
  return (
    <Tabs
      screenOptions={{
        headerTintColor: tc('#7c16e0'),
        tabBarActiveTintColor: tc('#9100cf'),
        tabBarInactiveTintColor: tc('#18131b'),
        tabBarLabelStyle: { fontSize: 12, fontWeight: '600' },
        sceneStyle: { backgroundColor: tc('#f6f7fb') },
        tabBarStyle: { backgroundColor: tc('#ffffff'), borderTopColor: tc('#e6e1ea') },
        headerStyle: { backgroundColor: tc('#ffffff') },
        headerTitleStyle: { color: tc('#18131b') },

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
