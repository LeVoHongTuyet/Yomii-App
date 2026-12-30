import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router, useLocalSearchParams } from 'expo-router';
import { useEffect } from 'react';
import { Pressable, StyleSheet, Text, View, useWindowDimensions } from 'react-native';
import Animated, {
  Easing,
  FadeInDown,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withDelay,
  withRepeat,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Coin } from '../components/Coin';
import { useAuth } from '../hooks/useAuth';
import { useTheme, useThemed } from '../hooks/useTheme';
import { formatNumber, formatVnd, receiptTime } from '../services/wallet';

const deep = '#2b0f45';
const purple = '#7c1fe0';
const HERO = 300;
// Pháo giấy: vị trí ngang (tỉ lệ màn hình), màu, độ trễ
const CONFETTI = [
  [0.08, '#ffd34d', 0], [0.2, '#ff7ab6', 180], [0.33, '#7ee0b5', 60], [0.47, '#ffd34d', 260],
  [0.6, '#b98cff', 120], [0.72, '#ff7ab6', 320], [0.84, '#7ee0b5', 40], [0.94, '#ffd34d', 220],
];
// Xu bay quanh linh vật: vị trí và độ trễ
const COINS = [
  [-118, 70, 0, 26], [112, 40, 250, 22], [-96, 190, 500, 18], [120, 170, 150, 24],
];

export default function TopUpSuccess() {
  const params = useLocalSearchParams();
  const { user } = useAuth();
  const { top, bottom } = useSafeAreaInsets();
  const { width } = useWindowDimensions();
  const s = useThemed(sBase);
  const tm = useTheme();
  const coins = Number(params.coins) || 0;
  const bonus = Number(params.bonus) || 0;

  const goHome = () => {
    if (router.canDismiss()) router.dismissAll();
    router.navigate('/');
  };

  return (
    <View style={[s.screen, { paddingBottom: Math.max(bottom, 16) }]}>
      <LinearGradient colors={['#6a1fc9', '#4a128f', '#2f0b5e']} style={{ height: HERO + top, paddingTop: top, overflow: 'hidden' }}>
        <View style={[g.bubble, { width: 240, height: 240, right: -80, top: -60 }]} />
        <View style={[g.bubble, { width: 140, height: 140, left: -50, top: 160 }]} />
        {CONFETTI.map(([x, color, delay], i) => (
          <Confetti key={i} x={x * width} color={color} delay={delay} index={i} />
        ))}
        <Mascot />
      </LinearGradient>

      <View style={s.card}>
        <CheckBadge />
        <Animated.View entering={FadeInDown.delay(380).duration(420)} style={{ alignItems: 'center' }}>
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
            <Coin size={34} />
            <Text style={s.plus}>+{formatNumber(coins + bonus)} xu</Text>
          </View>
          <Text style={s.title}>Nạp xu thành công</Text>
          <Text style={s.sub}>
            Số xu hiện có <Text style={{ fontWeight: '900', color: tm.fg(deep) }}>{formatNumber(user?.coins ?? 0)} xu</Text>
          </Text>
        </Animated.View>
        <Animated.View entering={FadeInDown.delay(520).duration(420)} style={s.receipt}>
          <Row label="Gói" value={bonus ? `${formatNumber(coins)} xu + ${formatNumber(bonus)} xu tặng` : `${formatNumber(coins)} xu`} />
          <Row label="Số tiền" value={formatVnd(params.price)} />
          <Row label="Phương thức" value={params.method} />
          <Row label="Thời gian" value={receiptTime(params.createdAt)} />
          <Row label="Mã giao dịch" value={params.code} selectable />
        </Animated.View>
      </View>

      <Animated.View entering={FadeInDown.delay(650).duration(420)} style={{ paddingHorizontal: 18, gap: 10, marginTop: 'auto' }}>
        <Pressable accessibilityRole="button" onPress={goHome} style={s.primary}>
          <Text style={{ color: 'white', fontSize: 16.5, fontWeight: '800' }}>Về trang chủ</Text>
        </Pressable>
        <Pressable accessibilityRole="button" onPress={() => router.replace('/top-up')} style={s.secondary}>
          <Text style={{ color: tm.fg(purple), fontSize: 15.5, fontWeight: '800' }}>Nạp thêm xu</Text>
        </Pressable>
      </Animated.View>
    </View>
  );
}

function Row({ label, value, selectable }) {
  const s = useThemed(sBase);
  return (
    <View style={s.row}>
      <Text style={s.rowLabel}>{label}</Text>
      <Text selectable={selectable} style={s.rowValue}>{value}</Text>
    </View>
  );
}

// Linh vật nảy lên khi vào màn, sau đó bay lơ lửng nhẹ
function Mascot() {
  const reduce = useReducedMotion();
  const pop = useSharedValue(reduce ? 1 : 0);
  const float = useSharedValue(0);

  useEffect(() => {
    if (reduce) return;
    pop.set(withSpring(1, { damping: 9, stiffness: 120, mass: 0.9 }));
    float.set(
      withDelay(700, withRepeat(withTiming(1, { duration: 1500, easing: Easing.inOut(Easing.sin) }), -1, true)),
    );
  }, [reduce, pop, float]);

  const style = useAnimatedStyle(() => ({
    opacity: Math.min(1, pop.get() * 2),
    transform: [
      { translateY: (1 - pop.get()) * 90 - float.get() * 10 },
      { scale: 0.55 + pop.get() * 0.45 },
      { rotate: `${(1 - pop.get()) * -14 + (float.get() - 0.5) * 3}deg` },
    ],
  }));

  return (
    <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', paddingBottom: 24 }}>
      {COINS.map(([x, y, delay, size], i) => (
        <FloatingCoin key={i} x={x} y={y} delay={delay} size={size} />
      ))}
      <Animated.Image
        accessibilityLabel="Linh vật Yomii ôm rương xu"
        source={require('../../assets/topup-mascot.png')}
        style={[{ width: 220, height: 220 }, style]}
      />
    </View>
  );
}

function FloatingCoin({ x, y, delay, size }) {
  const reduce = useReducedMotion();
  const t = useSharedValue(reduce ? 1 : 0);
  const bob = useSharedValue(0);
  useEffect(() => {
    if (reduce) return;
    t.set(withDelay(300 + delay, withSpring(1, { damping: 10 })));
    bob.set(withDelay(900 + delay, withRepeat(withTiming(1, { duration: 1100 + delay, easing: Easing.inOut(Easing.sin) }), -1, true)));
  }, [reduce, t, bob, delay]);
  const style = useAnimatedStyle(() => ({
    opacity: t.get(),
    transform: [{ translateY: -bob.get() * 8 }, { scale: t.get() }, { rotate: `${bob.get() * 20 - 10}deg` }],
  }));
  return (
    <Animated.View style={[{ position: 'absolute', left: '50%', marginLeft: x - size / 2, top: y }, style]}>
      <Coin size={size} />
    </Animated.View>
  );
}

// Pháo giấy rơi một lần từ trên xuống
function Confetti({ x, color, delay, index }) {
  const reduce = useReducedMotion();
  const fall = useSharedValue(0);
  useEffect(() => {
    if (reduce) return;
    fall.set(withDelay(delay, withTiming(1, { duration: 2200 + (index % 3) * 300, easing: Easing.out(Easing.quad) })));
  }, [reduce, fall, delay, index]);
  const style = useAnimatedStyle(() => ({
    opacity: fall.get() < 0.85 ? 1 : (1 - fall.get()) / 0.15,
    transform: [
      { translateY: -20 + fall.get() * (HERO + 40) },
      { translateX: Math.sin(fall.get() * 6 + index) * 14 },
      { rotate: `${fall.get() * (index % 2 ? 540 : -480)}deg` },
    ],
  }));
  if (reduce) return null;
  return (
    <Animated.View
      style={[
        { position: 'absolute', left: x, top: 0, width: index % 3 ? 8 : 6, height: index % 3 ? 14 : 6, borderRadius: index % 3 ? 2 : 3, backgroundColor: color },
        style,
      ]}
    />
  );
}

// Dấu tích xanh: vòng tròn bật ra, sóng lan tỏa, rồi dấu tích nảy vào
function CheckBadge() {
  const reduce = useReducedMotion();
  const circle = useSharedValue(reduce ? 1 : 0);
  const tick = useSharedValue(reduce ? 1 : 0);
  const wave = useSharedValue(0);
  useEffect(() => {
    if (reduce) return;
    circle.set(withDelay(150, withSpring(1, { damping: 11, stiffness: 200 })));
    tick.set(withDelay(330, withSpring(1, { damping: 8, stiffness: 260 })));
    wave.set(withDelay(250, withRepeat(withSequence(withTiming(1, { duration: 1100 }), withTiming(0, { duration: 0 })), 3, false)));
  }, [reduce, circle, tick, wave]);

  const circleStyle = useAnimatedStyle(() => ({ transform: [{ scale: circle.get() }] }));
  const tickStyle = useAnimatedStyle(() => ({
    opacity: Math.min(1, tick.get() * 1.4),
    transform: [{ scale: tick.get() }, { rotate: `${(1 - tick.get()) * -45}deg` }],
  }));
  const waveStyle = useAnimatedStyle(() => ({
    opacity: wave.get() ? 0.45 * (1 - wave.get()) : 0,
    transform: [{ scale: 1 + wave.get() * 0.9 }],
  }));

  return (
    <View style={g.badgeWrap} accessible accessibilityLabel="Thành công">
      <Animated.View style={[g.badge, { backgroundColor: '#22b573' }, waveStyle]} />
      <Animated.View style={[g.badge, g.badgeRing, circleStyle]}>
        <Animated.View style={tickStyle}>
          <Ionicons name="checkmark-sharp" size={34} color="white" />
        </Animated.View>
      </Animated.View>
    </View>
  );
}

const g = StyleSheet.create({
  bubble: { position: 'absolute', borderRadius: 999, backgroundColor: 'rgba(255,255,255,0.07)' },
  badgeWrap: { position: 'absolute', top: -34, alignSelf: 'center', width: 68, height: 68, alignItems: 'center', justifyContent: 'center' },
  badge: { position: 'absolute', width: 68, height: 68, borderRadius: 34 },
  badgeRing: {
    backgroundColor: '#22b573',
    borderWidth: 4,
    borderColor: 'white',
    alignItems: 'center',
    justifyContent: 'center',
    boxShadow: '0 6px 16px rgba(34,181,115,0.45)',
  },
});

const sBase = StyleSheet.create({
  screen: { flex: 1, backgroundColor: '#fbf7f2' },
  card: {
    marginTop: -36,
    marginHorizontal: 16,
    backgroundColor: '#ffffff',
    borderRadius: 26,
    paddingTop: 46,
    paddingHorizontal: 18,
    paddingBottom: 8,
    boxShadow: '0 10px 30px rgba(60,20,90,0.12)',
  },
  plus: { fontSize: 36, fontWeight: '900', color: '#e6a210', letterSpacing: -0.5 },
  title: { fontSize: 20, fontWeight: '800', color: deep, marginTop: 6 },
  sub: { fontSize: 14, color: '#7b6f86', marginTop: 4 },
  receipt: { marginTop: 16, borderTopWidth: 1, borderStyle: 'dashed', borderTopColor: '#e3d9ec', paddingTop: 8 },
  row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', paddingVertical: 7, gap: 12 },
  rowLabel: { color: '#8b7f96', fontSize: 14 },
  rowValue: { color: deep, fontSize: 14, fontWeight: '800', flexShrink: 1, textAlign: 'right' },
  primary: { backgroundColor: purple, height: 54, borderRadius: 27, alignItems: 'center', justifyContent: 'center', boxShadow: '0 8px 18px rgba(124,31,224,0.3)' },
  secondary: { backgroundColor: '#efe6fb', height: 50, borderRadius: 25, alignItems: 'center', justifyContent: 'center' },
});
