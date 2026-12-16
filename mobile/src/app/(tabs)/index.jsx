import { router } from 'expo-router';
import { useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, Text, View } from 'react-native';

import Chip from '../../components/Chip';
import StoryCard from '../../components/StoryCard';
import { useStories } from '../../hooks/useStories';

export default function Home() {
  const [sort, setSort] = useState('new');
  const { stories, loading, error, refresh, loadMore } = useStories({ sort });

  return (
    <View className="flex-1">
      <View className="flex-row gap-2 px-4 pt-4">
        <Chip label="Mới nhất" active={sort === 'new'} onPress={() => setSort('new')} />
        <Chip label="Xem nhiều" active={sort === 'views'} onPress={() => setSort('views')} />
      </View>

      {error ? (
        <Pressable className="m-4 rounded-xl bg-red-50 p-4" onPress={refresh}>
          <Text className="text-red-700">{error}</Text>
          <Text className="mt-1 font-semibold text-red-700">Chạm để thử lại</Text>
        </Pressable>
      ) : null}

      <FlatList
        data={stories}
        keyExtractor={(story) => String(story.id)}
        numColumns={2}
        columnWrapperClassName="justify-between"
        contentContainerClassName="p-4"
        renderItem={({ item }) => (
          <StoryCard story={item} onPress={() => router.push(`/story/${item.id}`)} />
        )}
        refreshing={false}
        onRefresh={refresh}
        onEndReached={loadMore}
        onEndReachedThreshold={0.3}
        ListEmptyComponent={
          !loading && !error ? <Text className="mt-10 text-center text-gray-500">Chưa có truyện nào.</Text> : null
        }
        ListFooterComponent={loading ? <ActivityIndicator color="#7c16e0" /> : null}
      />
    </View>
  );
}
