import { Ionicons } from '@expo/vector-icons';
import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Pressable, View } from 'react-native';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import EventChip from './EventChip';
import Text from './ThemedText';
import { offerEmailVerify } from '../services/emailVerify';

const purple = '#8200d9';

// GM10: điểm danh nhận xu. Ở Trang chủ (compact) chỉ hiện khi hôm nay chưa điểm danh.
export default function CheckInCard({ compact = false, onClaimed }) {
  const { user, getCheckIn, checkIn } = useAuth();
  const { data, reload } = useLoad(getCheckIn, { enabled: !!user });
  const [fresh, setFresh] = useState(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [failed, setFailed] = useState(false);
  // Quay lại màn hình (có thể đã sang ngày mới) thì hỏi lại server
  useFocusEffect(useCallback(() => {
    if (!user) return;
    setFresh(null);
    reload();
  }, [user, reload]));

  const status = fresh || data;
  if (!user || !status) return null;
  if (compact && status.checkedToday && (!message || failed)) return null;

  async function claim() {
    setBusy(true);
    setMessage('');
    setFailed(false);
    try {
      const result = await checkIn();
      setFresh(result.status);
      setMessage(result.claimed ? `+${result.coins} xu! Số dư ${result.balance} xu.` : 'Hôm nay bạn đã điểm danh rồi.');
      if (result.claimed) onClaimed?.(result);
    } catch (e) {
      offerEmailVerify(e);
      setFailed(true);
      setMessage(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={{ borderRadius: 18, padding: 14, gap: 10, backgroundColor: tc('#fff6e0'), borderWidth: 1, borderColor: tc('#f3dfae'),
      marginVertical: compact ? 8 : 0 }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Ionicons name="calendar" size={24} color={tc('#b26b00')} />
        <View style={{ flex: 1 }}>
          <Text accessibilityRole="header" style={{ fontWeight: '900', fontSize: 16, color: tc('#3f0b52') }}>Điểm danh nhận xu</Text>
          <Text style={{ color: tc('#6b5a3a'), fontSize: 13 }}>
            {status.streak ? `Chuỗi ${status.streak} ngày liên tiếp` : `Điểm danh mỗi ngày, ngày thứ 7 được ${status.week[6]?.coins ?? 0} xu`}
          </Text>
        </View>
      </View>
      <EventChip multiplier={status.event?.multiplier} name={status.event?.name} />
      <View style={{ flexDirection: 'row', gap: 5 }}>
        {status.week.map((d) => (
          <View key={d.day} accessible accessibilityLabel={`Ngày ${d.day}, ${d.coins} xu${d.done ? ', đã nhận' : d.today ? ', hôm nay' : ''}`}
            style={{ flex: 1, alignItems: 'center', paddingVertical: 6, borderRadius: 10, gap: 2,
              backgroundColor: d.done ? tc('#ffd166') : tc('#ffffff'),
              borderWidth: d.today ? 2 : 1, borderColor: d.today ? tc('#d99a00') : tc('#f0e3c4') }}>
            {d.done ? <Ionicons name="checkmark" size={14} color={tc('#5c3b00')} />
              : <Text style={{ fontSize: 11, color: tc('#8a6d3b') }}>N{d.day}</Text>}
            <Text style={{ fontSize: 12, fontWeight: '800', color: tc('#5c3b00') }}>{d.coins}</Text>
          </View>
        ))}
      </View>
      {message ? <Text accessibilityLiveRegion="polite" style={{ color: failed ? tc('#b42318') : tc('#1d7a4d'), fontWeight: '700' }}>{message}</Text> : null}
      {!status.checkedToday ? (
        <Pressable accessibilityRole="button" accessibilityState={{ busy }} disabled={busy} onPress={claim}
          style={{ minHeight: 46, borderRadius: 23, alignItems: 'center', justifyContent: 'center', flexDirection: 'row', gap: 8,
            backgroundColor: tc(purple) }}>
          {busy ? <ActivityIndicator color="#fff" /> : null}
          <Text style={{ color: '#fff', fontWeight: '900' }}>Điểm danh · +{status.reward} xu</Text>
        </Pressable>
      ) : (
        <Text style={{ color: tc('#6b5a3a'), fontSize: 13 }}>Đã điểm danh hôm nay. Quay lại ngày mai để giữ chuỗi.</Text>
      )}
    </View>
  );
}
