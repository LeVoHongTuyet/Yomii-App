import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useCallback } from 'react';
import { View } from 'react-native';

import Chip from '../../components/Chip';
import ComicReader from '../../components/ComicReader';
import NovelReader from '../../components/NovelReader';
import Status from '../../components/Status';
import { getChapter } from '../../data/api';
import { useLoad } from '../../hooks/useLoad';

export default function Chapter() {
  const { id } = useLocalSearchParams();
  const fetcher = useCallback(() => getChapter(id), [id]);
  const { data: chapter, error, loading, reload } = useLoad(fetcher);

  if (loading || error) return <Status error={error} onRetry={reload} />;

  const go = (chapterId) => router.replace(`/chapter/${chapterId}`);

  return (
    <View className="flex-1">
      <Stack.Screen options={{ title: `Chương ${chapter.number}: ${chapter.title}` }} />

      {chapter.type === 'NOVEL' ? (
        <NovelReader key={chapter.id} content={chapter.content} />
      ) : (
        <ComicReader key={chapter.id} pages={chapter.pages} />
      )}

      {chapter.previousChapterId || chapter.nextChapterId ? (
        <View className="flex-row justify-between border-t border-gray-200 bg-white px-4 pb-8 pt-3">
          <View>
            {chapter.previousChapterId ? (
              <Chip label="‹ Chương trước" onPress={() => go(chapter.previousChapterId)} />
            ) : null}
          </View>
          <View>
            {chapter.nextChapterId ? (
              <Chip label="Chương sau ›" onPress={() => go(chapter.nextChapterId)} />
            ) : null}
          </View>
        </View>
      ) : null}
    </View>
  );
}
