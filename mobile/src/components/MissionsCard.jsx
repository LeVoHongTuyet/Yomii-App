import { Ionicons } from '@expo/vector-icons';
import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Pressable, View } from 'react-native';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { missionBoost } from '../services/wallet';
import EventChip from './EventChip';
import Text from './ThemedText';
import { offerEmailVerify } from '../services/emailVerify';

const purple = '#8200d9';
const ICONS = { READ: 'book-outline', COMMENT: 'chatbubble-ellipses-outline', RATE: 'star-outline' };

// GM12: nhiệm vụ hằng ngày. Ở Trang chủ (compact) ẩn khi đã nhận hết thưởng hôm nay.
export default function MissionsCard({ compact = false, onClaimed }) {
  const { user, authed } = useAuth();
  const load = useCallback(() => authed(api.getMissions), [authed]);
  const { data, reload } = useLoad(load, { enabled: !!user });
  const [fresh, setFresh] = useState(null);
  const [busy, setBusy] = useState('');
  const [message, setMessage] = useState('');
  const [failed, setFailed] = useState(false);
  useFocusEffect(useCallback(() => {
    if (!user) return;
    setFresh(null);
    reload();
  }, [user, reload]));

  const missions = fresh || data;
  if (!user || !missions) return null;
  if (compact && missions.every((m) => m.claimed) && !message) return null;

  async function claim(key) {
    setBusy(key);
    setMessage('');
    setFailed(false);
    try {
      const result = await authed(api.claimMission, key);
      setFresh(result.missions);
      setMessage(result.claimed ? `+${result.coins} xu! Số dư ${result.balance} xu.` : 'Bạn đã nhận thưởng nhiệm vụ này.');
      if (result.claimed) onClaimed?.(result);
    } catch (e) {
      offerEmailVerify(e);
      setFailed(true);
      setMessage(e.message);
    } finally {
      setBusy('');
    }
  }

  return (
    <View style={{ borderRadius: 18, padding: 14, gap: 10, backgroundColor: tc('#f1ecff'), borderWidth: 1, borderColor: tc('#ddd0fb'),
      marginVertical: compact ? 8 : 0 }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Ionicons name="trophy-outline" size={24} color={tc(purple)} />
        <View style={{ flex: 1 }}>
          <Text accessibilityRole="header" style={{ fontWeight: '900', fontSize: 16, color: tc('#3f0b52') }}>Nhiệm vụ hằng ngày</Text>
          <Text style={{ color: tc('#5c4f75'), fontSize: 13 }}>Làm xong bấm nhận xu, nhiệm vụ làm mới mỗi ngày</Text>
        </View>
      </View>
      <EventChip multiplier={missionBoost(missions)} />
      {missions.map((m) => (
        <View key={m.key} style={{ flexDirection: 'row', alignItems: 'center', gap: 10, padding: 10, borderRadius: 14,
          backgroundColor: tc('#ffffff') }}>
          <Ionicons name={ICONS[m.key] || 'checkmark-circle-outline'} size={20} color={tc('#6a3fb5')} />
          <View style={{ flex: 1, gap: 4 }}>
            <Text style={{ fontWeight: '800', color: tc('#3f0b52') }}>{m.title}</Text>
            <View accessible accessibilityLabel={`Tiến độ ${m.progress} trên ${m.target}`}
              style={{ height: 6, borderRadius: 3, backgroundColor: tc('#ece4fb'), overflow: 'hidden' }}>
              <View style={{ height: 6, width: `${Math.round((m.progress / m.target) * 100)}%`, backgroundColor: tc(purple) }} />
            </View>
            <Text style={{ fontSize: 12, color: tc('#6b6472') }}>{m.progress}/{m.target} · +{m.coins} xu{m.baseCoins && m.coins > m.baseCoins ? ` (thường ${m.baseCoins})` : ''}</Text>
          </View>
          {m.claimed ? (
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4 }}>
              <Ionicons name="checkmark-circle" size={18} color={tc('#1d7a4d')} />
              <Text style={{ color: tc('#1d7a4d'), fontWeight: '800', fontSize: 13 }}>Đã nhận</Text>
            </View>
          ) : (
            <Pressable accessibilityRole="button" accessibilityLabel={`Nhận ${m.coins} xu nhiệm vụ ${m.title}`}
              accessibilityState={{ disabled: !m.done || !!busy, busy: busy === m.key }} disabled={!m.done || !!busy}
              onPress={() => claim(m.key)}
              style={{ minHeight: 40, minWidth: 72, paddingHorizontal: 14, borderRadius: 20, alignItems: 'center', justifyContent: 'center',
                backgroundColor: m.done ? tc(purple) : tc('#c9b8e6') }}>
              {busy === m.key ? <ActivityIndicator color="#fff" /> : <Text style={{ color: '#fff', fontWeight: '900' }}>Nhận</Text>}
            </Pressable>
          )}
        </View>
      ))}
      {message ? <Text accessibilityLiveRegion="polite" style={{ color: failed ? tc('#b42318') : tc('#1d7a4d'), fontWeight: '700' }}>{message}</Text> : null}
    </View>
  );
}
