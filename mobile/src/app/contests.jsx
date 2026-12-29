import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import { useCallback } from 'react';
import { FlatList, Pressable, View } from 'react-native';
import Status from '../components/Status';
import Text from '../components/ThemedText';
import * as api from '../data/api';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { deadlineText, phaseInfo, prizeText } from '../services/contest';

const ink = '#3f0b52';

// Danh sách cuộc thi viết: đang diễn ra lên đầu
export default function Contests() {
  const load = useCallback(() => api.getContests(), []);
  const { data, error, loading, reload } = useLoad(load);

  if (!data) return (<><Stack.Screen options={{ title: 'Cuộc thi viết' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);
  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Cuộc thi viết' }} />
      <FlatList
        data={data}
        keyExtractor={(item) => String(item.id)}
        onRefresh={reload}
        refreshing={loading}
        contentContainerStyle={{ padding: 16, gap: 12 }}
        ListHeaderComponent={<Text style={{ color: tc('#6b6472') }}>Tác giả gửi truyện dự thi, bạn đọc bình chọn truyện mình thích. Truyện đạt giải nhận xu thưởng.</Text>}
        ListEmptyComponent={<Text style={{ color: tc('#85627c'), textAlign: 'center', padding: 24 }}>Chưa có cuộc thi nào. Quay lại sau nhé!</Text>}
        renderItem={({ item }) => {
          const phase = phaseInfo(item.phase);
          return (
            <Pressable accessibilityRole="button" accessibilityLabel={`${item.title}, ${phase.label}`}
              onPress={() => router.push('/contest/' + item.id)}
              style={{ padding: 16, borderRadius: 18, backgroundColor: tc('#fff'), borderWidth: 1, borderColor: tc('#f0e2ea'), gap: 6 }}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
                <Ionicons name="ribbon" size={22} color={tc('#b5650d')} />
                <Text style={{ flex: 1, fontWeight: '900', fontSize: 17, color: tc(ink) }} numberOfLines={2}>{item.title}</Text>
                <View style={{ paddingHorizontal: 10, paddingVertical: 4, borderRadius: 12, backgroundColor: tc(phase.bg) }}>
                  <Text style={{ fontSize: 12, fontWeight: '800', color: tc(phase.color) }}>{phase.label}</Text>
                </View>
              </View>
              {item.theme ? <Text style={{ color: tc('#5b1fb0'), fontWeight: '700' }}>Chủ đề: {item.theme}</Text> : null}
              {prizeText(item) ? <Text style={{ color: tc('#b5650d') }}>{prizeText(item)}</Text> : null}
              <Text style={{ color: tc('#6b6472'), fontSize: 13 }}>{deadlineText(item)} · {item.entries} truyện dự thi</Text>
            </Pressable>
          );
        }}
      />
    </View>
  );
}
