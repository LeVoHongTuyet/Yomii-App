import Ionicons from '@expo/vector-icons/Ionicons';
import { BlurView } from 'expo-blur';
import { useEffect, useState } from 'react';
import { Image, Keyboard, Platform, Pressable, StyleSheet, View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { useAuth } from '../hooks/useAuth';
import { useTheme } from '../hooks/useTheme';

const BAR_HEIGHT = 62;
const PAD = 6;
const purple = '#8a1fd6';
const purpleDark = '#c48bff'; // tím sáng hơn cho nền tối
const gray = '#8e8e93'; // màu xám hệ thống của iOS
const spring = { damping: 18, stiffness: 220, mass: 0.7 };

const icons = { index: 'home', search: 'compass', library: 'library', profile: 'person' };

// Khoảng cách từ đáy màn hình tới mép trên thanh tab, để nội dung cuộn không bị thanh tab che
export function useTabBarSpace() {
  const { bottom } = useSafeAreaInsets();
  return BAR_HEIGHT + Math.max(bottom, 12) + 16;
}

// Thanh tab nổi bo tròn kiểu Facebook: ô sáng trượt theo tab đang chọn, icon nảy nhẹ khi bấm
// Tabs của expo-router truyền emitter và navigateToTab (không có navigation như React Navigation gốc)
export default function FloatingTabBar({ state, descriptors, emitter, navigateToTab }) {
  const { bottom } = useSafeAreaInsets();
  const { user } = useAuth();
  const { dark } = useTheme();
  const [width, setWidth] = useState(0);
  const [keyboard, setKeyboard] = useState(false);
  const tabWidth = width ? (width - PAD * 2) / state.routes.length : 0;
  const x = useSharedValue(0);

  useEffect(() => {
    x.set(withSpring(state.index * tabWidth, spring));
  }, [state.index, tabWidth, x]);

  // Android đẩy thanh tab lên trên bàn phím, nên ẩn đi khi đang gõ
  useEffect(() => {
    if (Platform.OS !== 'android') return;
    const show = Keyboard.addListener('keyboardDidShow', () => setKeyboard(true));
    const hide = Keyboard.addListener('keyboardDidHide', () => setKeyboard(false));
    return () => {
      show.remove();
      hide.remove();
    };
  }, []);

  const indicator = useAnimatedStyle(() => ({ transform: [{ translateX: x.get() }] }));

  if (keyboard) return null;

  return (
    <View pointerEvents="box-none" style={[s.wrap, { bottom: Math.max(bottom, 12) }]}>
      <View
        accessibilityRole="tablist"
        style={[s.bar, dark && s.barDark]}
        onLayout={(e) => setWidth(e.nativeEvent.layout.width)}
      >
        {/* Lớp kính mờ kiểu iOS: làm mờ nội dung phía sau rồi phủ một lớp trắng trong suốt */}
        <BlurView
          intensity={dark ? 50 : 40}
          tint={dark ? 'systemChromeMaterialDark' : 'systemChromeMaterialLight'}
          style={[StyleSheet.absoluteFill, s.glass]}
        />
        <View pointerEvents="none" style={[StyleSheet.absoluteFill, s.sheen, dark && s.sheenDark]} />
        {tabWidth ? <Animated.View style={[s.indicator, dark && s.indicatorDark, { width: tabWidth }, indicator]} /> : null}
        {state.routes.map((route, index) => {
          const focused = state.index === index;
          // Tab chưa mở lần nào là route "giữ chỗ" của expo-router, có thể chưa có descriptor theo key
          const options = (descriptors[route.key] ?? descriptors[route.name])?.options ?? {};
          const onPress = () => {
            const event = emitter.emit({ type: 'tabPress', target: route.key, canPreventDefault: true });
            if (!focused && !event.defaultPrevented) navigateToTab(route.key);
          };
          const onLongPress = () => emitter.emit({ type: 'tabLongPress', target: route.key });
          return (
            <TabButton
              key={route.key}
              name={icons[route.name] ?? 'ellipse'}
              label={options.title ?? route.name}
              avatar={route.name === 'profile' ? user?.avatar : null}
              focused={focused}
              dark={dark}
              onPress={onPress}
              onLongPress={onLongPress}
            />
          );
        })}
      </View>
    </View>
  );
}

function TabButton({ name, label, avatar, focused, dark, onPress, onLongPress }) {
  const active = dark ? purpleDark : purple;
  const scale = useSharedValue(1);
  const style = useAnimatedStyle(() => ({ transform: [{ scale: scale.get() }] }));

  const press = () => {
    scale.set(withSequence(withTiming(0.8, { duration: 90 }), withSpring(1, { damping: 8, stiffness: 260 })));
    onPress();
  };

  return (
    <Pressable
      accessibilityRole="tab"
      accessibilityLabel={label}
      accessibilityState={{ selected: focused }}
      onPress={press}
      onLongPress={onLongPress}
      style={s.tab}
    >
      <Animated.View style={style}>
        {avatar ? (
          <View style={[s.avatarRing, focused && { borderColor: active }]}>
            <Image source={{ uri: avatar }} style={s.avatar} />
          </View>
        ) : (
          <Ionicons name={focused ? name : `${name}-outline`} size={26} color={focused ? active : gray} />
        )}
      </Animated.View>
    </Pressable>
  );
}

const s = StyleSheet.create({
  wrap: { position: 'absolute', left: 16, right: 16, alignItems: 'center' },
  bar: {
    width: '100%',
    maxWidth: 520,
    height: BAR_HEIGHT,
    flexDirection: 'row',
    padding: PAD,
    borderRadius: BAR_HEIGHT / 2,
    backgroundColor: Platform.OS === 'android' ? 'rgba(250,250,252,0.94)' : 'transparent',
    borderWidth: StyleSheet.hairlineWidth,
    borderColor: 'rgba(255,255,255,0.9)',
    boxShadow: '0 10px 30px rgba(0,0,0,0.12), 0 1px 3px rgba(0,0,0,0.06)',
  },
  barDark: {
    backgroundColor: Platform.OS === 'android' ? 'rgba(30,27,36,0.95)' : 'transparent',
    borderColor: 'rgba(255,255,255,0.14)',
    boxShadow: '0 10px 30px rgba(0,0,0,0.5)',
  },
  sheenDark: { backgroundColor: 'rgba(40,36,48,0.35)', borderTopColor: 'rgba(255,255,255,0.18)' },
  indicatorDark: { backgroundColor: 'rgba(255,255,255,0.14)' },
  glass: { borderRadius: BAR_HEIGHT / 2, overflow: 'hidden' },
  // Ánh sáng nhẹ ở mép trên như kính
  sheen: {
    borderRadius: BAR_HEIGHT / 2,
    backgroundColor: 'rgba(255,255,255,0.35)',
    borderTopWidth: 1,
    borderTopColor: 'rgba(255,255,255,0.95)',
  },
  indicator: {
    position: 'absolute',
    top: PAD,
    bottom: PAD,
    left: PAD,
    borderRadius: (BAR_HEIGHT - PAD * 2) / 2,
    backgroundColor: 'rgba(120,120,128,0.14)', // ô chọn xám trong suốt như iOS
  },
  tab: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  avatarRing: { width: 32, height: 32, borderRadius: 16, borderWidth: 2, borderColor: 'rgba(255,255,255,0.9)', padding: 1 },
  avatar: { width: '100%', height: '100%', borderRadius: 14 },
});
