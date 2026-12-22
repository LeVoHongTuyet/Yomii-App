import { router } from 'expo-router';
import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, ScrollView, View } from 'react-native';
import Text from '../../components/ThemedText';

import Chip from '../../components/Chip';
import Input from '../../components/Input';
import StoryCard from '../../components/StoryCard';
import { getCategories } from '../../data/api';
import { useLoad } from '../../hooks/useLoad';
import { useStories } from '../../hooks/useStories';
import { storyTypes } from '../../services/storyType';
import { c as tc, tw } from '../../hooks/useTheme';

const TYPES = [
  { label: 'Tất cả', filter: {} },
  { label: storyTypes.COMIC, filter: { type: 'COMIC' } },
  { label: storyTypes.NOVEL, filter: { type: 'NOVEL' } },
  { label: 'Truyện ngắn', filter: { hasChapters: false } },
];

export default function Search() {
  const [text, setText] = useState('');
  const [keyword, setKeyword] = useState('');
  const [type, setType] = useState(0);
  const [category, setCategory] = useState('');
  const { data: categories } = useLoad(useCallback(() => getCategories(), []));

  // Đợi ngừng gõ rồi mới tìm
  useEffect(() => {
    const timer = setTimeout(() => setKeyword(text.trim()), 400);
    return () => clearTimeout(timer);
  }, [text]);

  const { stories, loading, error, refresh, loadMore } = useStories({ keyword, category, ...TYPES[type].filter });

  return (
    <View className="flex-1">
      <View className="gap-1 px-4 pt-4">
        <Input placeholder="Nhập tên truyện..." value={text} onChangeText={setText} />
        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerClassName="gap-2">
          {TYPES.map((t, index) => (
            <Chip key={t.label} label={t.label} active={type === index} onPress={() => setType(index)} />
          ))}
        </ScrollView>
        {categories?.length ? (
          <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerClassName="gap-2">
            <Chip label="Mọi thể loại" active={category === ''} onPress={() => setCategory('')} />
            {categories.map((c) => (
              <Chip key={c.id} label={c.name} active={category === c.id} onPress={() => setCategory(c.id)} />
            ))}
          </ScrollView>
        ) : null}
      </View>

      {error ? (
        <Pressable accessibilityRole="button" {...tw('m-4 rounded-xl bg-red-50 p-4')} onPress={refresh}>
          <Text {...tw('text-red-700')}>{error}</Text>
          <Text {...tw('mt-1 font-semibold text-red-700')}>Chạm để thử lại</Text>
        </Pressable>
      ) : null}

      <FlatList
        data={stories}
        keyExtractor={(story) => String(story.id)}
        numColumns={2}
        columnWrapperClassName="justify-between"
        contentContainerClassName="p-4"
        keyboardShouldPersistTaps="handled"
        renderItem={({ item }) => <StoryCard story={item} onPress={() => router.push(`/story/${item.id}`)} />}
        onEndReached={loadMore}
        onEndReachedThreshold={0.3}
        ListEmptyComponent={
          !loading && !error ? <Text {...tw('mt-10 text-center text-gray-500')}>Không tìm thấy truyện.</Text> : null
        }
        ListFooterComponent={loading ? <ActivityIndicator color={tc('#7c16e0')} /> : null}
      />
    </View>
  );
}
