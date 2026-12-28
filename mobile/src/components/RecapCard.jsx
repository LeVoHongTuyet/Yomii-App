import { Ionicons } from '@expo/vector-icons';
import { useState } from 'react';
import { ActivityIndicator, Pressable, View } from 'react-native';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';
import { recapHint, recapPoints } from '../services/recap';
import Text from './ThemedText';

const ink = '#3f0b52';
const purple = '#7b2bd0';

// AI1: "Chuyện gì đã xảy ra?" - tóm tắt vài chương gần nhất tính đến chương đang đọc,
// nên không lộ nội dung phía sau. Chỉ có cho truyện chữ, cần đăng nhập.
export default function RecapCard({ chapter, readAt }) {
  const { authed } = useAuth();
  const [state, setState] = useState({ status: 'idle' });

  async function load() {
    setState({ status: 'loading' });
    try {
      const recap = await authed(api.getRecap, chapter.id);
      setState({ status: 'done', recap });
    } catch (e) {
      setState({ status: 'error', message: e.message || 'Chưa tóm tắt được, thử lại sau nhé.' });
    }
  }

  const { status, recap } = state;
  const points = recapPoints(recap?.summary);
  return (
    <View style={{ marginHorizontal: 16, marginTop: 14, padding: 14, borderRadius: 18, gap: 8,
      backgroundColor: tc('#f6eeff'), borderWidth: 1, borderColor: tc('#e3d0fb') }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
        <Ionicons name="sparkles" size={20} color={tc(purple)} />
        <Text style={{ flex: 1, fontSize: 17, fontWeight: '900', color: tc(ink) }}>Chuyện gì đã xảy ra?</Text>
        {status === 'done' && <Pressable accessibilityRole="button" accessibilityLabel="Thu gọn tóm tắt"
          onPress={() => setState({ status: 'idle' })} hitSlop={10}>
          <Ionicons name="chevron-up" size={22} color={tc(purple)} />
        </Pressable>}
      </View>
      {status !== 'done' && <Text style={{ color: tc('#6d4f74'), lineHeight: 20 }}>{recapHint(readAt)}</Text>}
      {status === 'done' && <>
        <Text style={{ color: tc('#85627c'), fontSize: 13 }}>
          {recap.fromNumber === recap.toNumber ? `Chương ${recap.toNumber}` : `Chương ${recap.fromNumber}–${recap.toNumber}`}
        </Text>
        {points.map((point, i) => (
          <View key={i} style={{ flexDirection: 'row', gap: 8 }}>
            <Text style={{ color: tc(purple), fontWeight: '900' }}>•</Text>
            <Text style={{ flex: 1, color: tc(ink), lineHeight: 22, fontSize: 15 }}>{point}</Text>
          </View>
        ))}
        <Text style={{ color: tc('#957a92'), fontSize: 12 }}>Tóm tắt bằng AI, có thể chưa chính xác hoàn toàn.</Text>
      </>}
      {status === 'error' && <Text accessibilityLiveRegion="polite" style={{ color: tc('#c0392b') }}>{state.message}</Text>}
      {status !== 'done' && <Pressable accessibilityRole="button" disabled={status === 'loading'} onPress={load}
        accessibilityLabel={`Tóm tắt đến chương ${chapter.number}`}
        style={{ alignSelf: 'flex-start', flexDirection: 'row', alignItems: 'center', gap: 6, minHeight: 40,
          paddingHorizontal: 16, borderRadius: 20, backgroundColor: tc(purple), opacity: status === 'loading' ? 0.7 : 1 }}>
        {status === 'loading'
          ? <ActivityIndicator size="small" color="#fff" />
          : <Ionicons name="reader-outline" size={17} color="#fff" />}
        <Text style={{ color: '#fff', fontWeight: '800' }}>
          {status === 'loading' ? 'Đang tóm tắt…' : `Tóm tắt đến chương ${chapter.number}`}
        </Text>
      </Pressable>}
    </View>
  );
}
