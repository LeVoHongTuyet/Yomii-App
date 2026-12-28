import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Alert, Pressable, View } from 'react-native';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { formatCoins, freeAtText, shortfall } from '../services/wallet';
import Text from './ThemedText';

const purple = '#8200d9';

// TT3: chương đọc sớm chưa mở. Server không gửi nội dung; trả xu để đọc ngay hoặc chờ ngày miễn phí.
export default function LockedChapter({ chapter, onUnlocked, go }) {
  const { user, getWallet, unlockChapter } = useAuth();
  const load = useCallback(() => (user ? getWallet() : Promise.resolve(null)), [user, getWallet]);
  const wallet = useLoad(load);
  const [busy, setBusy] = useState(false);
  const balance = wallet.data?.coins ?? 0;
  const missing = shortfall(balance, chapter.price);
  const free = freeAtText(chapter.freeAt);

  function confirm() {
    if (!user) return router.push('/login');
    if (missing > 0) {
      return Alert.alert('Chưa đủ xu', `Bạn cần ${formatCoins(chapter.price)} xu, ví đang có ${formatCoins(balance)} xu. Nạp thêm ${formatCoins(missing)} xu?`, [
        { text: 'Để sau', style: 'cancel' },
        { text: 'Nạp xu', onPress: () => router.push('/wallet') },
      ]);
    }
    Alert.alert('Mở khóa chương?', `Dùng ${formatCoins(chapter.price)} xu để đọc ngay "Chương ${chapter.number}". Đã mở thì đọc lại không mất thêm xu.`, [
      { text: 'Hủy', style: 'cancel' },
      { text: `Mở khóa · ${formatCoins(chapter.price)} xu`, onPress: unlock },
    ]);
  }

  async function unlock() {
    setBusy(true);
    try {
      await unlockChapter(chapter.id);
      onUnlocked();
    } catch (e) {
      if (e.status === 402) {
        wallet.reload();
        Alert.alert('Chưa đủ xu', e.message, [
          { text: 'Để sau', style: 'cancel' },
          { text: 'Nạp xu', onPress: () => router.push('/wallet') },
        ]);
      } else {
        Alert.alert('Chưa mở được chương', e.message);
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ headerShown: true, title: `Chương ${chapter.number}` }} />
      <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', padding: 28, gap: 12 }}>
        <View style={{ width: 84, height: 84, borderRadius: 42, alignItems: 'center', justifyContent: 'center', backgroundColor: tc('#fff1d6') }}>
          <Ionicons name="lock-closed" size={40} color={tc('#9a5b00')} />
        </View>
        <Text accessibilityRole="header" style={{ fontSize: 22, fontWeight: '900', textAlign: 'center', color: tc('#3f0b52') }}>
          Chương {chapter.number}{chapter.title ? ': ' + chapter.title : ''}
        </Text>
        <Text style={{ textAlign: 'center', color: tc('#524959'), lineHeight: 22 }}>
          Chương đọc sớm. {free ? `Mở miễn phí lúc ${free}, ` : ''}hoặc dùng {formatCoins(chapter.price)} xu để đọc ngay.
        </Text>
        {user ? (
          <Text style={{ color: tc('#85627c') }}>
            Ví của bạn: {wallet.data ? `${formatCoins(balance)} xu` : '…'}
          </Text>
        ) : null}
        <Pressable accessibilityRole="button" accessibilityState={{ busy }} disabled={busy} onPress={confirm}
          style={{ flexDirection: 'row', alignItems: 'center', gap: 8, minHeight: 52, paddingHorizontal: 26, borderRadius: 26,
            marginTop: 8, backgroundColor: tc(purple) }}>
          {busy ? <ActivityIndicator color="#fff" /> : <Ionicons name={user ? 'lock-open' : 'log-in-outline'} size={20} color="#fff" />}
          <Text style={{ color: '#fff', fontWeight: '900', fontSize: 16 }}>
            {!user ? 'Đăng nhập để mở khóa' : missing > 0 ? 'Nạp xu để mở khóa' : `Mở khóa · ${formatCoins(chapter.price)} xu`}
          </Text>
        </Pressable>
        {/* GM23: gói tháng mở mọi chương đọc sớm */}
        <Pressable accessibilityRole="button" onPress={() => router.push(user ? '/wallet' : '/login')}
          style={{ flexDirection: 'row', alignItems: 'center', gap: 6, minHeight: 44, paddingHorizontal: 12 }}>
          <Ionicons name="diamond-outline" size={18} color={tc('#b7791f')} />
          <Text style={{ color: tc('#8a5a00'), fontWeight: '800' }}>Đọc miễn phí mọi chương với Gói tháng ›</Text>
        </Pressable>
        <View style={{ flexDirection: 'row', gap: 10, marginTop: 6 }}>
          {chapter.previousChapterId ? (
            <Pressable accessibilityRole="button" onPress={() => go(chapter.previousChapterId)} style={{ minHeight: 44, paddingHorizontal: 14, justifyContent: 'center' }}>
              <Text style={{ color: tc(purple), fontWeight: '800' }}>‹ Chương trước</Text>
            </Pressable>
          ) : null}
          {chapter.nextChapterId ? (
            <Pressable accessibilityRole="button" onPress={() => go(chapter.nextChapterId)} style={{ minHeight: 44, paddingHorizontal: 14, justifyContent: 'center' }}>
              <Text style={{ color: tc(purple), fontWeight: '800' }}>Chương sau ›</Text>
            </Pressable>
          ) : null}
        </View>
      </View>
    </View>
  );
}
