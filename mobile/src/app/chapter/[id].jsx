import { router, Stack, useFocusEffect, useLocalSearchParams } from 'expo-router';
import { useCallback, useMemo } from 'react';
import { useHistoryKey, rememberChapter } from '../../hooks/useHistory';
import { useAuth } from '../../hooks/useAuth';
import { View } from 'react-native';

import Chip from '../../components/Chip';
import ComicReader from '../../components/ComicReader';
import NovelReader from '../../components/NovelReader';
import Status from '../../components/Status';
import { getChapter } from '../../data/api';
import { useLoad } from '../../hooks/useLoad';
import { useReadingTimer } from '../../hooks/useReadingStats';

export default function Chapter() {
  const { id } = useLocalSearchParams();
  const fetcher = useCallback(() => getChapter(id), [id]);
  const { data: chapter, error, loading, reload } = useLoad(fetcher);
  const key = useHistoryKey();
  const { user, ready } = useAuth();
  useReadingTimer();
  const tracker = useMemo(() => {
    if (!key || !chapter || String(chapter.id) !== id) return null;
    let reached = 0;
    let saved = -1;
    let height = 0;
    let content = 0;
    const save = () => {
      if (reached <= saved) return;
      saved = reached;
      rememberChapter(key, chapter, reached).catch(console.warn);
    };
    const update = (offset) => {
      if (!height || !content) return;
      const range = content - height;
      const percent = offset >= range - 1 ? 100 : Math.floor((offset / range) * 100);
      reached = Math.max(reached, percent);
      // Ghi định kỳ khi cuộn, lưu phần còn lại khi rời màn hình.
      if (reached === 100 || reached >= saved + 5) save();
    };
    const measure = () => {
      if (chapter.type === 'NOVEL' && chapter.content?.trim()) update(0);
    };
    return {
      save,
      scrollProps: {
        scrollEventThrottle: 100,
        onLayout: (event) => {
          height = event.nativeEvent.layout.height;
          measure();
        },
        onContentSizeChange: (_, size) => {
          content = size;
          measure();
        },
        onScroll: ({ nativeEvent }) => {
          height = nativeEvent.layoutMeasurement.height;
          content = nativeEvent.contentSize.height;
          update(nativeEvent.contentOffset.y);
        },
      },
    };
  }, [key, chapter, id]);
  useFocusEffect(
    useCallback(() => {
      tracker?.save();
      return tracker?.save;
    }, [tracker]),
  );

  if (loading || error) return (
    <>
      {error ? <Stack.Screen options={{ headerShown: true, title: 'Đọc truyện' }} /> : null}
      <Status error={error} onRetry={reload} />
    </>
  );

  const go = (chapterId) => router.replace({
    pathname: '/chapter/[id]', params: { id: chapterId, type: chapter.type },
  });

  if (chapter.type === 'NOVEL') {
    const userId = user?.id ?? user?.username ?? 'guest';
    return (
      <View style={{ flex: 1 }}>
        <Stack.Screen options={{ headerShown: false }} />
        {ready ? <NovelReader key={JSON.stringify([userId, chapter.id])} userId={userId}
          chapter={chapter} scrollProps={tracker?.scrollProps} go={go} /> : <Status />}
      </View>
    );
  }

  return (
    <View className="flex-1">
      <Stack.Screen options={{ headerShown: true, title: `Chương ${chapter.number}: ${chapter.title}` }} />

      <ComicReader key={chapter.id} pages={chapter.pages} scrollProps={tracker?.scrollProps} />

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
