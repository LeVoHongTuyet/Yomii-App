import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import { useCallback, useEffect } from 'react';
import { Image, Pressable, View } from 'react-native';
import Text from './ThemedText';
import { getChapters, getStory } from '../data/api';
import { useLoad } from '../hooks/useLoad';
import { readingProgress } from '../services/library';
import Status from './Status';
import { c as tc } from '../hooks/useTheme';

export function Cover({ story, style }) {
  return story.coverImage ? (
    <Image source={{ uri: story.coverImage }} style={style} />
  ) : (
    <View style={[style, { backgroundColor: tc('#dfc5fa'), justifyContent: 'center', alignItems: 'center' }]}>
      <Ionicons name="book-outline" size={32} color={tc('#8101bb')} />
    </View>
  );
}

export default function ReadingRow({ entry, suggestion, onUnavailable }) {
  const storyId = entry?.storyId;
  const fetcher = useCallback(
    async () => {
      if (!storyId) return { story: suggestion, chapters: [] };
      const [{ story }, chapters] = await Promise.all([getStory(storyId), getChapters(storyId)]);
      return { story, chapters };
    },
    [storyId, suggestion],
  );
  const { data, error, status, reload } = useLoad(fetcher);
  useEffect(() => {
    if (status === 404 && storyId) onUnavailable(storyId);
  }, [status, storyId, onUnavailable]);
  if (status === 404) return null;
  if (error) return <Status error={error} onRetry={reload} />;
  const story = suggestion ?? data?.story;
  if (!story) return <View style={{ height: 108 }} />;
  const chapters = data?.chapters ?? [];
  const { position, total, progress } = entry ? readingProgress(chapters.map(chapter => chapter.id), entry) : {};
  const chapter = chapters[position - 1];
  let subtitle = story.authorName;
  if (entry) {
    subtitle = 'Chọn lại chương';
    if (chapter) {
      subtitle = story.hasChapters
        ? `Chương ${chapter.number} · Vị trí ${position}/${total}`
        : 'Truyện ngắn';
    }
  }
  return (
    <Pressable
      accessibilityRole="button"
      onPress={() => router.push(chapter
        ? { pathname: '/chapter/[id]', params: { id: chapter.id, type: story.type } }
        : '/story/' + story.id)}
      style={{
        flexDirection: 'row',
        alignItems: 'center',
        padding: 10,
        gap: 12,
        borderRadius: 18,
        backgroundColor: tc('#f2e6ff'),
      }}
    >
      <Cover story={story} style={{ width: 88, height: 88, borderRadius: 13 }} />
      <View style={{ flex: 1, gap: 6 }}>
        <Text numberOfLines={2} style={{ fontSize: 18, fontWeight: '800' }}>
          {story.title}
        </Text>
        <Text numberOfLines={1} style={{ color: tc('#675d71') }}>
          {subtitle}
        </Text>
        {chapter ? (
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
            <View style={{ flex: 1, height: 7, borderRadius: 4, backgroundColor: tc('#ddc7f3') }}>
              <View
                style={{ height: 7, borderRadius: 4, backgroundColor: tc('#9100cb'), width: progress + '%' }}
              />
            </View>
            <Text accessibilityLabel={`Đã đọc ${progress}%`} style={{ color: tc('#7900ac'), fontWeight: '700' }}>
              {progress}%
            </Text>
          </View>
        ) : null}
      </View>
    </Pressable>
  );
}
