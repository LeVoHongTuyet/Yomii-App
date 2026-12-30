import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { router } from 'expo-router';
import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, Modal, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import Animated, { Easing, interpolate, useAnimatedStyle, useSharedValue, withTiming } from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { scheduleOnRN } from 'react-native-worklets';

import { Coin, CoinPile } from '../components/Coin';
import PayButton from '../components/PayButton';
import { getCoinPackages } from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useTheme, useThemed } from '../hooks/useTheme';
import { formatNumber, formatVnd } from '../services/wallet';

const deep = '#2b0f45';
const purple = '#7c1fe0';
const green = '#138a5e';
const PILES = [1, 2, 3, 3, 4, 4];
const METHODS = [
  { id: 'bank', title: 'Chuyển khoản ngân hàng', note: 'Quét mã QR', icon: 'qr-code', color: '#0e9f6e' },
  { id: 'wallet', title: 'Ví điện tử', note: 'Mở app ví để xác nhận', icon: 'wallet', color: '#d6246e' },
  { id: 'card', title: 'Thẻ ngân hàng', note: 'Thẻ ATM nội địa, Visa, Mastercard', icon: 'card', color: '#2563eb' },
];

export default function TopUp() {
  const { user } = useAuth();
  const { top, bottom } = useSafeAreaInsets();
  const s = useThemed(sBase);
  const tm = useTheme();
  const [packages, setPackages] = useState(null);
  const [error, setError] = useState('');
  const [selected, setSelected] = useState('xu300');
  const [paying, setPaying] = useState(null);

  const load = useCallback(() => {
    getCoinPackages()
      .then((list) => {
        setPackages(list);
        setError('');
      })
      .catch((e) => setError(e.message));
  }, []);
  useEffect(load, [load]);

  const pack = packages?.find((p) => p.id === selected);
  const barHeight = 76 + Math.max(bottom, 12);

  if (!user) {
    return (
      <View style={[s.screen, { justifyContent: 'center', alignItems: 'center', padding: 28 }]}>
        <Coin size={64} />
        <Text style={[s.h2, { marginTop: 16 }]}>Đăng nhập để nạp xu</Text>
        <Pressable accessibilityRole="button" onPress={() => router.replace('/login')} style={[s.next, { marginTop: 18 }]}>
          <Text style={s.nextText}>Đăng nhập</Text>
        </Pressable>
      </View>
    );
  }

  return (
    <View style={s.screen}>
      <ScrollView contentContainerStyle={{ paddingBottom: barHeight + 16 }} showsVerticalScrollIndicator={false}>
        <LinearGradient colors={['#6a1fc9', '#4a128f', '#2f0b5e']} style={{ paddingTop: top + 6, paddingBottom: 50 }}>
          <View style={[g.bubble, { width: 220, height: 220, right: -70, top: -40 }]} />
          <View style={[g.bubble, { width: 120, height: 120, left: -40, bottom: -20 }]} />
          <View style={g.nav}>
            <Pressable accessibilityRole="button" accessibilityLabel="Quay lại" onPress={() => router.back()} style={g.round}>
              <Ionicons name="chevron-back" size={22} color="white" />
            </Pressable>
            <Text style={g.title}>Nạp xu</Text>
            <View style={{ width: 40 }} />
          </View>
          <View style={g.balance}>
            <Coin size={60} />
            <View style={{ marginLeft: 14 }}>
              <Text style={g.label}>Số xu của bạn</Text>
              <Text style={g.amount}>
                {formatNumber(user.coins)}
                <Text style={{ fontSize: 18 }}> xu</Text>
              </Text>
            </View>
          </View>
        </LinearGradient>

        <View style={s.sheet}>
          <Text style={s.h2}>Chọn gói</Text>
          {error ? (
            <Pressable accessibilityRole="button" onPress={load} style={{ paddingVertical: 24 }}>
              <Text style={{ color: tm.fg('#ad2031'), textAlign: 'center' }}>{error} Chạm để thử lại.</Text>
            </Pressable>
          ) : !packages ? (
            <ActivityIndicator color={tm.fg(purple)} style={{ marginVertical: 40 }} />
          ) : (
            <View style={s.grid}>
              {packages.map((p, i) => (
                <Package key={p.id} pack={p} pile={PILES[i] ?? 4} active={p.id === selected} onPress={() => setSelected(p.id)} />
              ))}
            </View>
          )}
        </View>
      </ScrollView>

      <View style={[s.bar, { height: barHeight, paddingBottom: Math.max(bottom, 12) }]}>
        <View style={{ flex: 1 }}>
          <Text style={s.barSmall}>{pack ? `${formatNumber(pack.coins + pack.bonus)} xu` : 'Chưa chọn gói'}</Text>
          <Text style={s.barPrice}>{pack ? formatVnd(pack.price) : '—'}</Text>
        </View>
        <Pressable
          accessibilityRole="button"
          accessibilityState={{ disabled: !pack }}
          disabled={!pack}
          onPress={() => setPaying(pack)}
          style={[s.next, !pack && { opacity: 0.5 }]}
        >
          <Text style={s.nextText}>Tiếp tục</Text>
        </Pressable>
      </View>

      {paying ? (
        <PaySheet
          pack={paying}
          onClose={() => setPaying(null)}
          onDone={(receipt) =>
            router.replace({
              pathname: '/top-up-success',
              params: {
                code: receipt.code,
                coins: receipt.coins,
                bonus: receipt.bonus,
                price: receipt.price,
                method: receipt.method,
                createdAt: receipt.createdAt,
              },
            })
          }
        />
      ) : null}
    </View>
  );
}

function Package({ pack, pile, active, onPress }) {
  const s = useThemed(sBase);
  const tm = useTheme();
  const best = pack.tag === 'Hời nhất';
  return (
    <Pressable
      accessibilityRole="radio"
      accessibilityState={{ checked: active }}
      accessibilityLabel={`${pack.coins} xu${pack.bonus ? `, tặng ${pack.bonus} xu` : ''}, ${formatVnd(pack.price)}`}
      onPress={onPress}
      style={[s.pack, active && s.packActive]}
    >
      {pack.tag ? (
        <View style={[g.tag, { backgroundColor: best ? '#ffd34d' : '#ff6a3d' }]}>
          <Text style={[g.tagText, { color: best ? '#5a3a00' : 'white' }]}>{pack.tag.toUpperCase()}</Text>
        </View>
      ) : null}
      {active ? (
        <View style={g.check}>
          <Ionicons name="checkmark" size={14} color="white" />
        </View>
      ) : null}
      <View style={{ position: 'absolute', right: 8, top: 12 }}>
        <CoinPile count={pile} size={22} />
      </View>
      <Text style={s.packAmount}>
        {formatNumber(pack.coins)}
        <Text style={s.packUnit}> xu</Text>
      </Text>
      {pack.bonus ? (
        <View style={s.bonus}>
          <Text style={s.bonusText}>+{formatNumber(pack.bonus)} tặng</Text>
        </View>
      ) : (
        <View style={{ height: 22 }} />
      )}
      <Text style={[s.packPrice, active && { color: tm.fg(purple) }]}>{formatVnd(pack.price)}</Text>
    </Pressable>
  );
}

// Bảng xác nhận trượt từ dưới lên
function PaySheet({ pack, onClose, onDone }) {
  const { topUp } = useAuth();
  const { bottom } = useSafeAreaInsets();
  const s = useThemed(sBase);
  const tm = useTheme();
  const [method, setMethod] = useState('bank');
  const [phase, setPhase] = useState('idle');
  const [error, setError] = useState('');
  const y = useSharedValue(700);

  useEffect(() => {
    // Trượt lên êm, chậm dần ở cuối, không nảy
    y.set(withTiming(0, { duration: 340, easing: Easing.out(Easing.cubic) }));
  }, [y]);

  const close = () => {
    if (phase !== 'idle') return;
    y.set(withTiming(700, { duration: 230 }, (finished) => finished && scheduleOnRN(onClose)));
  };

  async function pay() {
    setError('');
    setPhase('loading');
    const started = Date.now();
    try {
      const receipt = await topUp(pack.id, method);
      // Cho vòng quay chạy đủ lâu để người dùng thấy đang xử lý
      await new Promise((r) => setTimeout(r, Math.max(0, 1100 - (Date.now() - started))));
      setPhase('done');
      setTimeout(() => onDone(receipt), 900);
    } catch (e) {
      setPhase('idle');
      setError(e.message || 'Thanh toán không thành công. Vui lòng thử lại.');
    }
  }

  const sheet = useAnimatedStyle(() => ({ transform: [{ translateY: y.get() }] }));
  const shade = useAnimatedStyle(() => ({ opacity: interpolate(y.get(), [0, 700], [1, 0]) }));

  return (
    <Modal transparent visible statusBarTranslucent animationType="none" onRequestClose={close}>
      <Animated.View style={[StyleSheet.absoluteFill, { backgroundColor: 'rgba(20,6,36,0.55)' }, shade]}>
        <Pressable accessibilityRole="button" accessibilityLabel="Đóng" style={StyleSheet.absoluteFill} onPress={close} />
      </Animated.View>
      <Animated.View style={[s.paySheet, { paddingBottom: Math.max(bottom, 16) + 8 }, sheet]}>
        <View style={s.grabber} />
        <View style={{ flexDirection: 'row', alignItems: 'center', marginBottom: 14 }}>
          <Text style={[s.h2, { flex: 1 }]}>Xác nhận thanh toán</Text>
          <Pressable accessibilityRole="button" accessibilityLabel="Đóng" onPress={close} style={s.closeBtn}>
            <Ionicons name="close" size={20} color={tm.fg('#5d5168')} />
          </Pressable>
        </View>
        <View style={s.summary}>
          <CoinPile count={2} size={26} />
          <View style={{ flex: 1, marginLeft: 10 }}>
            <Text style={s.sumTitle}>{formatNumber(pack.coins + pack.bonus)} xu</Text>
            <Text style={s.sumSmall}>
              {pack.bonus ? `${formatNumber(pack.coins)} xu + ${formatNumber(pack.bonus)} xu tặng` : 'Không kèm xu tặng'}
            </Text>
          </View>
          <Text style={s.sumPrice}>{formatVnd(pack.price)}</Text>
        </View>

        <Text style={s.caption}>PHƯƠNG THỨC</Text>
        {METHODS.map((m) => {
          const on = m.id === method;
          return (
            <Pressable
              key={m.id}
              accessibilityRole="radio"
              accessibilityState={{ checked: on, disabled: phase !== 'idle' }}
              disabled={phase !== 'idle'}
              onPress={() => setMethod(m.id)}
              style={[s.method, on && s.methodOn]}
            >
              <View style={[g.methodIcon, { backgroundColor: m.color }]}>
                <Ionicons name={m.icon} size={20} color="white" />
              </View>
              <View style={{ flex: 1, marginLeft: 12 }}>
                <Text style={s.methodTitle}>{m.title}</Text>
                <Text style={s.methodNote}>
                  {m.note}
                </Text>
              </View>
              <View style={[s.radio, on && { borderColor: tm.fg(purple) }]}>
                {on ? <View style={[g.radioDot, { backgroundColor: tm.fg(purple) }]} /> : null}
              </View>
            </Pressable>
          );
        })}

        <View style={{ flexDirection: 'row', gap: 8, marginTop: 6, marginBottom: 14 }}>
          <Ionicons name="shield-checkmark" size={16} color={tm.fg(green)} style={{ marginTop: 1 }} />
          <Text style={[s.methodNote, { flex: 1, lineHeight: 18 }]}>
            Thanh toán được bảo mật. Xu không hết hạn và không đổi lại thành tiền.
          </Text>
        </View>
        {error ? <Text style={{ color: tm.fg('#ad2031'), marginBottom: 10, textAlign: 'center' }}>{error}</Text> : null}
        <PayButton label={`Thanh toán ${formatVnd(pack.price)}`} phase={phase} onPress={pay} />
      </Animated.View>
    </Modal>
  );
}

// Phần nền tím: giữ nguyên màu ở cả chế độ tối
const g = StyleSheet.create({
  bubble: { position: 'absolute', borderRadius: 999, backgroundColor: 'rgba(255,255,255,0.07)' },
  nav: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingHorizontal: 14, height: 52 },
  round: { width: 40, height: 40, borderRadius: 20, backgroundColor: 'rgba(255,255,255,0.14)', alignItems: 'center', justifyContent: 'center' },
  title: { color: 'white', fontSize: 18, fontWeight: '800' },
  balance: { flexDirection: 'row', alignItems: 'center', paddingHorizontal: 24, marginTop: 18 },
  label: { color: 'rgba(255,255,255,0.75)', fontSize: 14 },
  amount: { color: 'white', fontSize: 40, fontWeight: '900', letterSpacing: -0.5 },
  tag: { position: 'absolute', top: -10, left: 12, paddingHorizontal: 8, paddingVertical: 2, borderRadius: 8 },
  tagText: { fontSize: 10.5, fontWeight: '900', letterSpacing: 0.4 },
  check: {
    position: 'absolute',
    top: -8,
    right: -8,
    width: 24,
    height: 24,
    borderRadius: 12,
    backgroundColor: purple,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 2,
    borderColor: 'white',
  },
  methodIcon: { width: 40, height: 40, borderRadius: 12, alignItems: 'center', justifyContent: 'center' },
  radioDot: { width: 12, height: 12, borderRadius: 6 },
});

const sBase = StyleSheet.create({
  screen: { flex: 1, backgroundColor: '#fbf7f2' },
  sheet: {
    marginTop: -26,
    backgroundColor: '#fbf7f2',
    borderTopLeftRadius: 28,
    borderTopRightRadius: 28,
    paddingHorizontal: 18,
    paddingTop: 22,
  },
  h2: { fontSize: 20, fontWeight: '800', color: deep },
  grid: { flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'space-between', rowGap: 18, marginTop: 18 },
  pack: {
    width: '48.2%',
    minHeight: 116,
    backgroundColor: '#ffffff',
    borderRadius: 20,
    padding: 14,
    paddingTop: 16,
    borderWidth: 2,
    borderColor: '#ffffff',
    boxShadow: '0 4px 14px rgba(60,20,90,0.07)',
  },
  packActive: { borderColor: purple, backgroundColor: '#faf5ff' },
  packAmount: { fontSize: 22, fontWeight: '900', color: deep },
  packUnit: { fontSize: 13, fontWeight: '700', color: '#8b7f96' },
  bonus: { alignSelf: 'flex-start', backgroundColor: '#e3f6ec', borderRadius: 8, paddingHorizontal: 7, height: 22, justifyContent: 'center', marginTop: 4 },
  bonusText: { color: green, fontSize: 12, fontWeight: '800' },
  packPrice: { marginTop: 10, fontSize: 15, fontWeight: '800', color: '#3a2a4a' },
  bar: {
    position: 'absolute',
    left: 0,
    right: 0,
    bottom: 0,
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 18,
    paddingTop: 10,
    backgroundColor: '#ffffff',
    borderTopWidth: StyleSheet.hairlineWidth,
    borderTopColor: '#e7dfee',
  },
  barSmall: { color: '#7b6f86', fontSize: 13 },
  barPrice: { color: deep, fontSize: 21, fontWeight: '900' },
  next: { backgroundColor: purple, height: 54, borderRadius: 27, paddingHorizontal: 40, alignItems: 'center', justifyContent: 'center', boxShadow: '0 8px 18px rgba(124,31,224,0.3)' },
  nextText: { color: 'white', fontSize: 16.5, fontWeight: '800' },
  paySheet: {
    position: 'absolute',
    left: 0,
    right: 0,
    bottom: 0,
    backgroundColor: '#fbf7f2',
    borderTopLeftRadius: 28,
    borderTopRightRadius: 28,
    paddingHorizontal: 18,
    paddingTop: 8,
  },
  grabber: { alignSelf: 'center', width: 40, height: 5, borderRadius: 3, backgroundColor: '#ddd3e6', marginBottom: 12 },
  closeBtn: { width: 34, height: 34, borderRadius: 17, backgroundColor: '#efe8f4', alignItems: 'center', justifyContent: 'center' },
  summary: { flexDirection: 'row', alignItems: 'center', backgroundColor: '#fff4dc', borderRadius: 18, padding: 14 },
  sumTitle: { fontSize: 18, fontWeight: '900', color: deep },
  sumSmall: { fontSize: 13, color: '#8a6a3a', marginTop: 2 },
  sumPrice: { fontSize: 17, fontWeight: '900', color: deep },
  caption: { fontSize: 12.5, fontWeight: '800', color: '#8b7f96', letterSpacing: 0.6, marginTop: 18, marginBottom: 8 },
  method: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: '#ffffff',
    borderRadius: 16,
    padding: 12,
    marginBottom: 10,
    borderWidth: 2,
    borderColor: '#ffffff',
  },
  methodOn: { borderColor: purple, backgroundColor: '#faf5ff' },
  methodTitle: { fontSize: 15.5, fontWeight: '800', color: deep },
  methodNote: { fontSize: 12.5, color: '#7b6f86', marginTop: 2 },
  radio: { width: 22, height: 22, borderRadius: 11, borderWidth: 2, borderColor: '#cfc4da', alignItems: 'center', justifyContent: 'center' },
});
