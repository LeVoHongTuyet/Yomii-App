import { Ionicons } from '@expo/vector-icons';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { router, useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { Pressable, View } from 'react-native';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';
import { listenKey, listenSummary, resumeTarget } from '../services/listening';
import Text from './ThemedText';

// GM26: thẻ "Tiếp tục nghe" ở Trang chủ. Chạm là mở chương và phát tiếp đúng chỗ đã nghe.
export default function ContinueListening() {
  const { user, ready } = useAuth();
  const userId = user?.id ?? user?.username ?? 'guest';
  const [entry, setEntry] = useState(null);
  useFocusEffect(useCallback(() => {
    if (!ready) return;
    let live = true;
    AsyncStorage.getItem(listenKey(userId))
      .then((value) => { if (live) setEntry(value ? JSON.parse(value) : null); })
      .catch(() => {});
    return () => { live = false; };
  }, [ready, userId]));

  if (!entry) return null;
  const target = resumeTarget(entry);
  const next = target.listen === 'next';

  function dismiss() {
    setEntry(null);
    AsyncStorage.removeItem(listenKey(userId)).catch(() => {});
  }

  return (
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4, marginTop: 12, borderRadius: 18,
      backgroundColor: tc('#efe6fb'), borderWidth: 1, borderColor: tc('#dcc7f5') }}>
      <Pressable accessibilityRole="button"
        accessibilityLabel={`${next ? 'Nghe chương tiếp theo' : 'Tiếp tục nghe'} ${entry.storyTitle || ''}, ${listenSummary(entry)}`}
        onPress={() => router.push({ pathname: '/chapter/[id]', params: { id: target.id, type: 'NOVEL', listen: target.listen } })}
        style={{ flex: 1, flexDirection: 'row', alignItems: 'center', gap: 12, padding: 12 }}>
        <View style={{ width: 44, height: 44, borderRadius: 22, alignItems: 'center', justifyContent: 'center', backgroundColor: tc('#8200d9') }}>
          <Ionicons name="play" size={22} color="#fff" style={{ marginLeft: 2 }} />
        </View>
        <View style={{ flex: 1 }}>
          <Text style={{ color: tc('#6a3aa8'), fontSize: 12, fontWeight: '800' }}>{next ? 'NGHE CHƯƠNG TIẾP' : 'TIẾP TỤC NGHE'}</Text>
          <Text numberOfLines={1} style={{ fontWeight: '900', fontSize: 16, color: tc('#2b0f45') }}>{entry.storyTitle || `Chương ${entry.number}`}</Text>
          <Text numberOfLines={1} style={{ color: tc('#6b6472'), fontSize: 13 }}>{listenSummary(entry)}</Text>
        </View>
      </Pressable>
      <Pressable accessibilityRole="button" accessibilityLabel="Ẩn thẻ tiếp tục nghe" onPress={dismiss}
        style={{ width: 44, height: 44, alignItems: 'center', justifyContent: 'center' }}>
        <Ionicons name="close" size={20} color={tc('#85627c')} />
      </Pressable>
    </View>
  );
}
