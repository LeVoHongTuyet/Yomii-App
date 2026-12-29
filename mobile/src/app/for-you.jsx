import { router, Stack } from 'expo-router';
import { useCallback } from 'react';
import { FlatList, Pressable, View, useWindowDimensions } from 'react-native';
import { Cover } from '../components/ReadingRow';
import Status from '../components/Status';
import Text from '../components/ThemedText';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';

const ink = '#340931';
const purple = '#9000ca';

// Toàn bộ gợi ý theo thói quen đọc, kèm lý do gợi ý
export default function ForYou() {
  const { optional } = useAuth();
  const load = useCallback(() => optional(api.getRecommendations, 30), [optional]);
  const { data, error, loading, reload } = useLoad(load);
  const width = Math.min(useWindowDimensions().width, 620) - 24;

  if (!data) return (<><Stack.Screen options={{ title: 'Dành cho bạn' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);
  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Dành cho bạn' }} />
      <FlatList
        data={data}
        numColumns={3}
        keyExtractor={(item) => String(item.story.id)}
        onRefresh={reload}
        refreshing={loading}
        style={{ width, alignSelf: 'center' }}
        columnWrapperStyle={{ gap: 8 }}
        contentContainerStyle={{ paddingVertical: 12 }}
        ListHeaderComponent={<Text style={{ color: tc('#765574'), marginBottom: 12 }}>Chọn theo thể loại bạn hay đọc, truyện bạn thích và truyện mà người đọc giống bạn cũng đọc.</Text>}
        ListEmptyComponent={<Text style={{ textAlign: 'center', color: tc('#765574'), padding: 24 }}>Đọc thêm vài truyện để nhận gợi ý hợp gu nhé.</Text>}
        renderItem={({ item }) => (
          <Pressable accessibilityRole="button" accessibilityHint={item.reason} onPress={() => router.push('/story/' + item.story.id)}
            style={{ width: (width - 16) / 3, gap: 4, marginBottom: 16 }}>
            <Cover story={item.story} style={{ width: '100%', aspectRatio: 0.74, borderRadius: 11, backgroundColor: tc('#f1e4f5') }} />
            <Text numberOfLines={2} style={{ fontSize: 15, fontWeight: '800', color: tc(ink) }}>{item.story.title}</Text>
            <Text numberOfLines={2} style={{ fontSize: 12, color: tc(purple) }}>{item.reason}</Text>
          </Pressable>
        )}
      />
    </View>
  );
}
