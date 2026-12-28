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
import { activeFilterCount, exploreQuery, LENGTH_OPTIONS, SORT_OPTIONS, STATUS_OPTIONS, toggleCategory } from '../../services/exploreFilters';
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
  // GM16: nhiều thể loại cùng lúc, trạng thái, số chương, cách sắp xếp
  const [categories, setCategories] = useState([]);
  const [status, setStatus] = useState('');
  const [length, setLength] = useState(0);
  const [sort, setSort] = useState('new');
  const [showFilters, setShowFilters] = useState(false);
  const active = activeFilterCount({ categories, status, length });
  const { data: allCategories } = useLoad(useCallback(() => getCategories(), []));

  // Đợi ngừng gõ rồi mới tìm
  useEffect(() => {
    const timer = setTimeout(() => setKeyword(text.trim()), 400);
    return () => clearTimeout(timer);
  }, [text]);

  const { stories, loading, error, refresh, loadMore } = useStories(
    exploreQuery({ keyword, typeFilter: TYPES[type].filter, categories, status, length, sort }));

  return (
    <View className="flex-1">
      <View className="gap-1 px-4 pt-4">
        <Input placeholder="Nhập tên truyện..." value={text} onChangeText={setText} />
        {/* AI3: tìm bằng mô tả */}
        <Pressable accessibilityRole="button" onPress={() => router.push('/ai-search')}
          style={{ flexDirection: 'row', alignItems: 'center', gap: 6, alignSelf: 'flex-start', paddingVertical: 6 }}>
          <Text style={{ color: tc('#7c16e0'), fontWeight: '800' }}>✨ Tìm bằng mô tả (AI)</Text>
        </Pressable>
        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerClassName="gap-2">
          {TYPES.map((t, index) => (
            <Chip key={t.label} label={t.label} active={type === index} onPress={() => setType(index)} />
          ))}
        </ScrollView>
        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerClassName="gap-2">
          <Chip label={active ? `Bộ lọc (${active}) ${showFilters ? '▲' : '▼'}` : `Bộ lọc ${showFilters ? '▲' : '▼'}`}
            active={showFilters || active > 0} onPress={() => setShowFilters(!showFilters)} />
          {SORT_OPTIONS.map((o) => (
            <Chip key={o.value} label={o.label} active={sort === o.value} onPress={() => setSort(o.value)} />
          ))}
        </ScrollView>
        {showFilters ? (
          <View className="gap-1">
            <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerClassName="gap-2">
              {STATUS_OPTIONS.map((o) => (
                <Chip key={o.label} label={o.label} active={status === o.value} onPress={() => setStatus(o.value)} />
              ))}
            </ScrollView>
            <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerClassName="gap-2">
              {LENGTH_OPTIONS.map((o, index) => (
                <Chip key={o.label} label={o.label} active={length === index} onPress={() => setLength(index)} />
              ))}
            </ScrollView>
            {allCategories?.length ? (
              <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerClassName="gap-2">
                <Chip label="Mọi thể loại" active={!categories.length} onPress={() => setCategories([])} />
                {allCategories.map((c) => (
                  <Chip key={c.id} label={c.name} active={categories.includes(c.id)}
                    onPress={() => setCategories((list) => toggleCategory(list, c.id))} />
                ))}
              </ScrollView>
            ) : null}
            {active ? (
              <Pressable accessibilityRole="button" onPress={() => { setCategories([]); setStatus(''); setLength(0); }}
                style={{ minHeight: 40, justifyContent: 'center', alignSelf: 'flex-start' }}>
                <Text style={{ color: tc('#7c16e0'), fontWeight: '700' }}>Xóa bộ lọc</Text>
              </Pressable>
            ) : null}
          </View>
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
