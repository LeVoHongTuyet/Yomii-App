import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Alert, Pressable, View } from 'react-native';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { bundleLabel, formatCoins } from '../services/wallet';
import Text from './ThemedText';

// GM13: mở khóa một lần mọi chương đọc sớm còn khóa của truyện, rẻ hơn mở từng chương.
// lockedCount: số chương khóa trên danh sách, đổi thì hỏi lại giá
export default function BundleUnlock({ storyId, lockedCount, onUnlocked }) {
  const { user, authed } = useAuth();
  const load = useCallback(() => authed(api.getBundle, storyId), [authed, storyId, lockedCount]); // eslint-disable-line react-hooks/exhaustive-deps
  const { data } = useLoad(load, { enabled: !!user && lockedCount >= 2 });
  const [busy, setBusy] = useState(false);
  if (lockedCount < 2) return null;
  if (!user) {
    return (
      <Pressable accessibilityRole="button" onPress={() => router.push('/login')}
        style={{ margin: 16, marginBottom: 4, padding: 12, borderRadius: 16, backgroundColor: tc('#fff1d6'), flexDirection: 'row', gap: 8, alignItems: 'center' }}>
        <Ionicons name="lock-open-outline" size={20} color={tc('#9a5b00')} />
        <Text style={{ flex: 1, color: tc('#7a4700'), fontWeight: '700' }}>Đăng nhập để mở trọn bộ {lockedCount} chương đọc sớm với giá ưu đãi</Text>
      </Pressable>
    );
  }
  if (!data || !data.chapters) return null;

  function confirm() {
    Alert.alert('Mở khóa trọn bộ?', `Mở ${data.chapters} chương đọc sớm còn khóa với giá ${formatCoins(data.price)} xu`
      + (data.discount ? ` (giá lẻ ${formatCoins(data.fullPrice)} xu, giảm ${data.discount}%).` : '.'), [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Mở khóa', onPress: unlock },
    ]);
  }

  async function unlock() {
    setBusy(true);
    try {
      const result = await authed(api.unlockBundle, storyId, data.price);
      Alert.alert('Đã mở khóa', `Đã mở ${result.chapters} chương. Số dư còn ${formatCoins(result.coins)} xu.`);
      onUnlocked?.();
    } catch (e) {
      if (e.status === 402) {
        Alert.alert('Không đủ xu', e.message, [
          { text: 'Để sau', style: 'cancel' },
          { text: 'Nạp xu', onPress: () => router.push('/wallet') },
        ]);
      } else {
        Alert.alert('Chưa mở khóa được', e.message);
        onUnlocked?.();
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Pressable accessibilityRole="button" accessibilityState={{ busy }} disabled={busy} onPress={confirm}
      style={{ margin: 16, marginBottom: 4, padding: 12, borderRadius: 16, backgroundColor: tc('#fff1d6'), borderWidth: 1,
        borderColor: tc('#f1c27d'), flexDirection: 'row', gap: 10, alignItems: 'center' }}>
      {busy ? <ActivityIndicator color={tc('#9a5b00')} /> : <Ionicons name="lock-open" size={22} color={tc('#9a5b00')} />}
      <View style={{ flex: 1 }}>
        <Text style={{ color: tc('#7a4700'), fontWeight: '900' }}>{bundleLabel(data)}</Text>
        {data.discount ? (
          <Text style={{ color: tc('#9a5b00'), fontSize: 12 }}>Mở lẻ {formatCoins(data.fullPrice)} xu, tiết kiệm {formatCoins(data.fullPrice - data.price)} xu</Text>
        ) : null}
      </View>
      <Ionicons name="chevron-forward" size={18} color={tc('#9a5b00')} />
    </Pressable>
  );
}
