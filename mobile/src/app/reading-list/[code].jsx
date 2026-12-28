import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useCallback } from 'react';
import { Pressable, View } from 'react-native';
import ListStories from '../../components/ListStories';
import Status from '../../components/Status';
import Text from '../../components/ThemedText';
import * as api from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import { useLoad } from '../../hooks/useLoad';
import { c as tc } from '../../hooks/useTheme';

// GM25: xem danh sách đọc người khác chia sẻ (mở từ link /l/{code} → yomii://reading-list/{code})
export default function SharedReadingList() {
  const { code } = useLocalSearchParams();
  const { optional } = useAuth();
  const load = useCallback(() => optional(api.getSharedReadingList, code), [optional, code]);
  const { data, error, loading, reload } = useLoad(load);

  if (!data) return (<><Stack.Screen options={{ title: 'Danh sách đọc' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);

  const header = (
    <View style={{ gap: 6, paddingBottom: 8 }}>
      <Text accessibilityRole="header" style={{ fontSize: 22, fontWeight: '900', color: tc('#3f0b52') }}>{data.name}</Text>
      <Text style={{ color: tc('#85627c') }}>Của {data.owner} · {data.stories.length} truyện</Text>
      {data.description ? <Text style={{ color: tc('#524959'), lineHeight: 21 }}>{data.description}</Text> : null}
      {data.mine ? (
        <Pressable accessibilityRole="button" onPress={() => router.replace({ pathname: '/reading-lists/[id]', params: { id: data.id } })}
          style={{ flexDirection: 'row', alignItems: 'center', gap: 6, minHeight: 44 }}>
          <Ionicons name="create-outline" size={18} color={tc('#8200d9')} />
          <Text style={{ color: tc('#8200d9'), fontWeight: '800' }}>Đây là danh sách của bạn · Quản lý ›</Text>
        </Pressable>
      ) : null}
    </View>
  );

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: data.name }} />
      <ListStories stories={data.stories} header={header} empty="Danh sách này chưa có truyện." />
    </View>
  );
}
