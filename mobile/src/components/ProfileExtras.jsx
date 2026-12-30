import FontAwesome5 from '@expo/vector-icons/FontAwesome5';
import Ionicons from '@expo/vector-icons/Ionicons';
import MaterialCommunityIcons from '@expo/vector-icons/MaterialCommunityIcons';
import { router } from 'expo-router';
import { useState } from 'react';
import { ActivityIndicator, Alert, Pressable, StyleSheet, Text, View } from 'react-native';

import { useAuth } from '../hooks/useAuth';
import { useTheme } from '../hooks/useTheme';
import { Cover } from './ReadingRow';

const deep = '#2b0f45';
const gold = '#e9b949';
const days = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'];
const soon = (title) => Alert.alert(title, 'Tính năng này sắp ra mắt.');

// Hạn VIP là ngày cuối còn hiệu lực ("2027-01-21"). Trả số ngày còn lại, 0 nếu không còn VIP.
export function vipDaysLeft(vipUntil) {
  const [y, m, d] = String(vipUntil || '').split('-').map(Number);
  if (!y) return 0;
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  return Math.max(0, Math.round((new Date(y, m - 1, d) - today) / 86400000) + 1);
}

// VIP ở trên, ví xu ở dưới, gộp chung một thẻ
export function MemberCard({ coins, vipUntil }) {
  const m = M;
  const left = vipDaysLeft(vipUntil);
  const [, mm, dd] = String(vipUntil || '').split('-');
  return (
    <View style={m.card}>
      <Pressable
        accessibilityRole="button"
        onPress={() => soon('Yomii VIP')}
        style={[m.row, { paddingHorizontal: 12, paddingVertical: 10 }]}
      >
        <MaterialCommunityIcons name="crown-outline" size={26} color="#ffd66b" />
        <View style={{ flex: 1 }}>
          <Text style={{ color: 'white', fontSize: 16, fontWeight: '800' }}>{left ? 'Yomii VIP' : 'Nâng cấp VIP'}</Text>
          <Text style={{ color: '#d9c6ee', fontSize: 12 }}>
            {left ? `Còn ${left} ngày · hết hạn ${dd}/${mm}` : 'Đọc sớm chương mới, tặng thêm xu'}
          </Text>
        </View>
        {left ? (
          <Ionicons name="chevron-forward" size={20} color="#d9c6ee" />
        ) : (
          <View style={m.upgrade}>
            <Text style={{ color: '#4a2a00', fontSize: 13, fontWeight: '800' }}>Nâng cấp</Text>
          </View>
        )}
      </Pressable>
      <View style={m.wallet}>
        <View style={m.coin}>
          <FontAwesome5 name="coins" size={19} color="#8a5a00" />
        </View>
        <View style={{ flex: 1 }}>
          <Text style={{ color: '#854f0b', fontSize: 12 }}>Ví xu</Text>
          <Text style={{ color: '#633806', fontSize: 22, fontWeight: '900' }}>{coins.toLocaleString('vi-VN')} xu</Text>
        </View>
        <Pressable accessibilityRole="button" onPress={() => router.push('/top-up')} style={m.topUp}>
          <Ionicons name="add" size={18} color="white" />
          <Text style={{ color: 'white', fontSize: 14, fontWeight: '800' }}>Nạp xu</Text>
        </Pressable>
      </View>
    </View>
  );
}

// Điểm danh trong tuần: ngày đã nhận có dấu tích, hôm nay viền cam, ngày còn lại hiện số xu sẽ nhận
export function CheckInCard({ checkIn }) {
  const t = useTheme();
  const m = M;
  const { checkIn: claim } = useAuth();
  const [busy, setBusy] = useState(false);
  if (!checkIn) return null;
  const reward = checkIn.rewards[checkIn.today];

  async function press() {
    setBusy(true);
    try {
      await claim();
    } catch (e) {
      Alert.alert('Không điểm danh được', e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={[m.checkIn, { backgroundColor: t.bg('white'), borderColor: t.bg('#f1e6cf') }]}>
      <View style={[m.row, { justifyContent: 'space-between', marginBottom: 12 }]}>
        <Text style={{ color: t.fg(deep), fontSize: 16, fontWeight: '800' }}>Điểm danh mỗi ngày</Text>
        <Pressable
          accessibilityRole="button"
          accessibilityState={{ disabled: checkIn.done || busy }}
          disabled={checkIn.done || busy}
          onPress={press}
          style={[m.claim, checkIn.done && { backgroundColor: t.bg('#efeaf1') }]}
        >
          {busy ? (
            <ActivityIndicator size="small" color="#4a2a00" />
          ) : (
            <Text style={{ color: checkIn.done ? t.fg('#7b7283') : '#4a2a00', fontSize: 13, fontWeight: '800' }}>
              {checkIn.done ? 'Đã nhận hôm nay' : `Nhận +${reward}`}
            </Text>
          )}
        </Pressable>
      </View>
      <View style={{ flexDirection: 'row', gap: 6 }}>
        {days.map((label, i) => {
          const done = checkIn.days[i];
          const today = i === checkIn.today;
          return (
            <View
              key={label}
              accessibilityLabel={`${label}: ${done ? 'đã điểm danh' : '+' + checkIn.rewards[i] + ' xu'}`}
              style={{ flex: 1, alignItems: 'center', gap: 4 }}
            >
              <View style={[m.day, { backgroundColor: t.bg('#f7efe0') }, done && m.dayDone, today && !done && m.dayToday]}>
                {done ? (
                  <Ionicons name="checkmark" size={16} color="#633806" />
                ) : (
                  <Text style={{ fontSize: 12, color: today ? '#633806' : t.fg('#a08a6a') }}>+{checkIn.rewards[i]}</Text>
                )}
              </View>
              <Text style={{ fontSize: 11, color: done || today ? t.fg('#854f0b') : t.fg('#a08a6a') }}>{label}</Text>
            </View>
          );
        })}
      </View>
    </View>
  );
}

// Tối đa 3 truyện đọc dở gần nhất, bấm vào là đọc tiếp chương đang đọc
export function ContinueReading({ books }) {
  const t = useTheme();
  const m = M;
  if (!books?.length) return null;
  return (
    <>
      <View style={[m.row, { justifyContent: 'space-between', marginTop: 24, marginBottom: 12 }]}>
        <Text style={{ fontSize: 22, fontWeight: '900', color: t.fg(deep) }}>Đọc tiếp</Text>
        <Pressable accessibilityRole="button" onPress={() => router.push('/library')} style={{ minHeight: 44, justifyContent: 'center' }}>
          <Text style={{ color: t.fg('#8a3fd6'), fontSize: 14, fontWeight: '600' }}>Xem tất cả</Text>
        </Pressable>
      </View>
      <View style={{ flexDirection: 'row', gap: 10 }}>
        {books.slice(0, 3).map((book) => (
          <Pressable
            key={book.id}
            accessibilityRole="button"
            accessibilityLabel={`Đọc tiếp ${book.title}, chương ${book.entry.number}`}
            onPress={() => router.push({ pathname: '/chapter/[id]', params: { id: book.entry.id, type: book.type } })}
            style={{ flex: 1 }}
          >
            <View>
              <Cover story={book} style={m.cover} />
              <View style={m.track}>
                <View style={[m.fill, { width: `${book.progress}%` }]} />
              </View>
            </View>
            <Text numberOfLines={1} style={{ marginTop: 6, fontSize: 14, fontWeight: '700', color: t.fg(deep) }}>
              {book.title}
            </Text>
            <Text style={{ fontSize: 12, color: t.fg('#7b7283') }}>Chương {book.entry.number}</Text>
          </Pressable>
        ))}
      </View>
    </>
  );
}

const M = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: 10 },
  card: { marginTop: 16, padding: 4, borderRadius: 24, backgroundColor: deep },
  upgrade: { paddingHorizontal: 12, paddingVertical: 6, borderRadius: 14, backgroundColor: gold },
  wallet: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    padding: 12,
    borderRadius: 20,
    backgroundColor: '#fff4dc',
  },
  coin: {
    width: 44,
    height: 44,
    borderRadius: 22,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: '#ffd66b',
  },
  topUp: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    minHeight: 40,
    paddingHorizontal: 14,
    borderRadius: 20,
    backgroundColor: '#8a2be2',
  },
  checkIn: {
    marginTop: 12,
    padding: 14,
    borderRadius: 20,
    borderWidth: 1,
    borderColor: '#f1e6cf',
    backgroundColor: 'white',
  },
  claim: {
    minHeight: 32,
    minWidth: 76,
    paddingHorizontal: 12,
    borderRadius: 16,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: '#ffd66b',
  },
  day: {
    width: '100%',
    height: 32,
    borderRadius: 10,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: '#f7efe0',
  },
  dayDone: { backgroundColor: '#ffd66b' },
  dayToday: { backgroundColor: 'white', borderWidth: 2, borderColor: '#ef9f27' },
  cover: { width: '100%', aspectRatio: 0.7, borderRadius: 12 },
  track: {
    position: 'absolute',
    left: 8,
    right: 8,
    bottom: 8,
    height: 4,
    borderRadius: 2,
    backgroundColor: '#ffffff88',
    overflow: 'hidden',
  },
  fill: { height: '100%', borderRadius: 2, backgroundColor: 'white' },
});
