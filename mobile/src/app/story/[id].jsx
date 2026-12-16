import { router, useLocalSearchParams } from 'expo-router';
import { useCallback } from 'react';
import { Image, ScrollView, Text, View } from 'react-native';

import Button from '../../components/Button';
import ChapterList from '../../components/ChapterList';
import Status from '../../components/Status';
import { getChapters, getStory } from '../../data/api';
import { useLoad } from '../../hooks/useLoad';

export default function StoryDetail() {
  const { id } = useLocalSearchParams();
  const fetcher = useCallback(() => Promise.all([getStory(id), getChapters(id)]), [id]);
  const { data, error, loading, reload } = useLoad(fetcher);

  if (loading || error) return <Status error={error} onRetry={reload} />;

  const [{ story, description }, chapters] = data;
  const open = (chapter) => router.push(`/chapter/${chapter.id}`);

  return (
    <ScrollView contentContainerClassName="gap-4 p-4 pb-10">
      <View className="flex-row gap-4">
        {story.coverImage ? (
          <Image source={{ uri: story.coverImage }} className="aspect-[2/3] w-32 rounded-xl bg-gray-200" />
        ) : (
          <View className="aspect-[2/3] w-32 items-center justify-center rounded-xl bg-violet-100">
            <Text className="text-3xl font-bold text-violet-400">{story.title.charAt(0)}</Text>
          </View>
        )}
        <View className="flex-1 gap-1">
          <Text className="text-xl font-bold text-gray-900">{story.title}</Text>
          {story.authorName ? <Text className="text-gray-500">{story.authorName}</Text> : null}
          <Text className="text-gray-500">{story.status}</Text>
          <Text className="text-gray-500">{story.viewCount} lượt xem</Text>
          <View className="mt-1 flex-row flex-wrap gap-2">
            {story.categories.map((category) => (
              <Text key={category.id} className="rounded-full bg-violet-100 px-3 py-1 text-xs text-primary">
                {category.name}
              </Text>
            ))}
          </View>
        </View>
      </View>

      {chapters.length > 0 ? (
        <Button title={story.hasChapters ? 'Đọc từ đầu' : 'Đọc truyện'} onPress={() => open(chapters[0])} />
      ) : null}
      {description ? <Text className="leading-6 text-gray-700">{description}</Text> : null}

      {/* Truyện ngắn chỉ có một phần nên không cần danh sách chương */}
      {story.hasChapters ? (
        <>
          <Text className="text-lg font-bold text-gray-900">Danh sách chương</Text>
          <ChapterList chapters={chapters} onPress={open} />
        </>
      ) : null}
    </ScrollView>
  );
}
