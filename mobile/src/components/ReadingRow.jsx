import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import { useCallback, useEffect } from 'react';
import { Image, Pressable, Text, View } from 'react-native';
import { getStory } from '../data/api';
import { useLoad } from '../hooks/useLoad';
import Status from './Status';

export function Cover({ story, style }) {
  return story.coverImage ? (
    <Image source={{ uri: story.coverImage }} style={style} />
  ) : (
    <View style={[style, { backgroundColor: '#dfc5fa', justifyContent: 'center', alignItems: 'center' }]}>
      <Ionicons name="book-outline" size={32} color="#8101bb" />
    </View>
  );
}

export default function ReadingRow({ entry, suggestion, onUnavailable }) {
  const storyId = entry?.storyId;
  const fetcher = useCallback(
    () => (storyId ? getStory(storyId) : Promise.resolve({ story: suggestion })),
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
  const chapters = Math.max(1, data?.chapterCount || 1);
  const completed = story.hasChapters ? Math.max(0, (entry?.number ?? 1) - 1) : 0;
  const progress = Math.min(100, Math.floor((completed * 100 + (entry?.percent ?? 0)) / chapters));
  return (
    <Pressable
      onPress={() => router.push(entry
        ? { pathname: '/chapter/[id]', params: { id: entry.id, type: entry.type } }
        : '/story/' + story.id)}
      style={{
        flexDirection: 'row',
        alignItems: 'center',
        padding: 10,
        gap: 12,
        borderRadius: 18,
        backgroundColor: '#f2e6ff',
      }}
    >
      <Cover story={story} style={{ width: 88, height: 88, borderRadius: 13 }} />
      <View style={{ flex: 1, gap: 6 }}>
        <Text numberOfLines={2} style={{ fontSize: 18, fontWeight: '800' }}>
          {story.title}
        </Text>
        <Text numberOfLines={1} style={{ color: '#675d71' }}>
          {entry
            ? story.hasChapters
              ? 'Chương ' + entry.number + ' / ' + data.chapterCount
              : 'Truyện ngắn'
            : story.authorName}
        </Text>
        {entry ? (
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
            <View style={{ flex: 1, height: 7, borderRadius: 4, backgroundColor: '#ddc7f3' }}>
              <View
                style={{ height: 7, borderRadius: 4, backgroundColor: '#9100cb', width: progress + '%' }}
              />
            </View>
            <Text accessibilityLabel={`Đã đọc ${progress}%`} style={{ color: '#7900ac', fontWeight: '700' }}>
              {progress}%
            </Text>
          </View>
        ) : null}
      </View>
    </Pressable>
  );
}
