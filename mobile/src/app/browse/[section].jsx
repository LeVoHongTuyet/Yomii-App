import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, View, useWindowDimensions } from 'react-native';
import Text from '../../components/ThemedText';
import { Rank } from '../../components/HomeExtras';
import { Pick, pickPageSize, suggestions, UpdateRow, useMinute } from '../../components/HomeShelves';
import { Cover } from '../../components/ReadingRow';
import StoryTypes from '../../components/StoryTypes';
import { useHistory } from '../../hooks/useHistory';
import { useStories } from '../../hooks/useStories';
import { sectionTitle } from '../../services/browse';
import { c as tc } from '../../hooks/useTheme';

const purple = '#9000ca';
const open = (story) => router.push('/story/' + story.id);

// Danh sách đầy đủ của một mục trên Trang chủ: popular (Thịnh hành), updates (Mới cập nhật),
// picks (Có thể bạn sẽ thích). Cuộn xuống cuối thì tải thêm.
export default function Browse() {
  const params = useLocalSearchParams();
  const section = ['popular', 'updates', 'picks'].includes(params.section) ? params.section : 'popular';
  const [type, setType] = useState(typeof params.type === 'string' ? params.type : '');
  const width = Math.min(useWindowDimensions().width, 620) - 24;
  const now = useMinute();
  const updatesList = section === 'updates';
  const popular = useStories({ sort: 'views', type, size: pickPageSize });
  const updates = useStories({ sort: 'updated', type });
  const { history } = useHistory();
  const current = updatesList ? updates : popular;
  const { stories, loading, error, refresh, loadMore } = current;
  const data = section === 'picks' ? suggestions(popular.stories, history, updates.stories) : stories;
  const [refreshing, setRefreshing] = useState(false);
  const columns = updatesList ? 1 : 3;
  const cell = (width - 16) / 3;

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: sectionTitle(section) }} />
      <FlatList
        key={section + type}
        style={{ width, alignSelf: 'center' }}
        contentContainerStyle={{ paddingTop: 12, paddingBottom: 24 }}
        data={data}
        numColumns={columns}
        columnWrapperStyle={columns > 1 ? { gap: 8 } : undefined}
        keyExtractor={(item) => String(item.id)}
        refreshing={refreshing}
        onRefresh={async () => {
          setRefreshing(true);
          await Promise.all([popular.refresh(), updates.refresh()]);
          setRefreshing(false);
        }}
        onEndReachedThreshold={0.5}
        onEndReached={error ? undefined : loadMore}
        ListHeaderComponent={
          <>
            <StoryTypes type={type} setType={setType} />
            {error ? (
              <Pressable accessibilityRole="button" onPress={refresh} style={{ minHeight: 48, justifyContent: 'center' }}>
                <Text style={{ color: tc('#ad2031'), padding: 14 }}>{error} Chạm để thử lại.</Text>
              </Pressable>
            ) : null}
          </>
        }
        renderItem={({ item, index }) => updatesList ? (
          <UpdateRow item={item} open={open} now={now} />
        ) : section === 'picks' ? (
          <Pick item={item} width={cell} open={open} />
        ) : (
          <Pressable accessibilityRole="button" onPress={() => open(item)} style={{ width: cell, marginBottom: 16 }}>
            <Cover story={item}
              style={{ width: '100%', aspectRatio: 0.82, borderRadius: 12, backgroundColor: tc('#efe6f6') }} />
            {index < 3 ? <Rank index={index} /> : null}
            <Text numberOfLines={2} style={{ marginTop: 6, fontWeight: '800', fontSize: 15 }}>{item.title}</Text>
            <Text style={{ color: tc('#6b626e'), fontSize: 12, marginTop: 3 }}>{item.viewCount} lượt xem</Text>
          </Pressable>
        )}
        ListEmptyComponent={!loading && !error
          ? <Text style={{ textAlign: 'center', marginTop: 36 }}>Chưa có truyện thuộc loại này.</Text> : null}
        ListFooterComponent={loading && !refreshing
          ? <ActivityIndicator color={tc(purple)} style={{ paddingVertical: 20 }} accessibilityLabel="Đang tải thêm truyện" />
          : null}
      />
    </View>
  );
}
