import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, View } from 'react-native';
import Text from '../../components/ThemedText';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Categories } from '../../components/HomeExtras';
import StoryCard from '../../components/StoryCard';
import StoryTypes from '../../components/StoryTypes';
import { getCategories } from '../../data/api';
import { useLoad } from '../../hooks/useLoad';
import { useStories } from '../../hooks/useStories';
import { c as tc } from '../../hooks/useTheme';

export default function Category() {
  const { id, name, type: initialType } = useLocalSearchParams();
  const [type, setType] = useState(initialType ?? '');
  const [refreshing, setRefreshing] = useState(false);
  const { data: categories, error: categoriesError, reload: reloadCategories } = useLoad(getCategories);
  const selected = categories?.find((item) => String(item.id) === id);
  const { stories, loading, error, refresh, loadMore } = useStories({ category: id, type, sort: 'views' });

  function changeCategory(item) {
    router.setParams({ id: String(item.id), name: item.name, type });
  }

  return (
    <SafeAreaView edges={['bottom']} style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: selected?.name ?? name ?? 'Thể loại' }} />
      <FlatList
        data={stories}
        numColumns={2}
        contentContainerStyle={{ padding: 14 }}
        columnWrapperStyle={{ justifyContent: 'space-between' }}
        keyExtractor={(item) => String(item.id)}
        onRefresh={async () => {
          setRefreshing(true);
          reloadCategories();
          try {
            await refresh();
          } finally {
            setRefreshing(false);
          }
        }}
        refreshing={refreshing}
        onEndReached={error ? undefined : loadMore}
        ListHeaderComponent={
          <View style={{ marginBottom: 16 }}>
            <StoryTypes type={type} setType={setType} />
            <Categories categories={categories} selected={selected} onSelect={changeCategory}
              error={categoriesError} onRetry={reloadCategories} />
          </View>
        }
        renderItem={({ item }) => <StoryCard story={item} onPress={() => router.push('/story/' + item.id)} />}
        ListEmptyComponent={
          !loading && !error ? (
            <Text style={{ textAlign: 'center', marginTop: 32 }}>Chưa có truyện phù hợp với bộ lọc này.</Text>
          ) : null
        }
        ListFooterComponent={
          error ? (
            <Pressable accessibilityRole="button" onPress={refresh} style={{ minHeight: 48, justifyContent: 'center' }}>
              <Text style={{ color: tc('#ad2031'), padding: 14 }}>{error} Chạm để thử lại.</Text>
            </Pressable>
          ) : loading ? (
            <ActivityIndicator color={tc('#9000ca')} />
          ) : null
        }
      />
    </SafeAreaView>
  );
}
