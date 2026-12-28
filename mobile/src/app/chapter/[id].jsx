import { router, Stack, useFocusEffect, useLocalSearchParams } from 'expo-router';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { useHistoryKey, rememberChapter, syncLibrary } from '../../hooks/useHistory';
import { useAuth } from '../../hooks/useAuth';
import { AppState, Pressable, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useReaderPrefs } from '../../hooks/useReaderPrefs';
import { markChapterRead, syncReadChapters } from '../../hooks/useReadChapters';

import Chip from '../../components/Chip';
import ComicReader from '../../components/ComicReader';
import LockedChapter from '../../components/LockedChapter';
import { loadOfflineChapter } from '../../hooks/useDownloads';
import NovelReader from '../../components/NovelReader';
import ChapterComments from '../../components/ChapterComments';
import Status from '../../components/Status';
import { getChapter } from '../../data/api';
import { useLoad } from '../../hooks/useLoad';
import { useReadingTimer } from '../../hooks/useReadingStats';
import { c as tc, tw } from '../../hooks/useTheme';

export default function Chapter() {
  // listen/sleep/until: nghe tiếp (GM26)
  const { id, mark, listen, sleep, until } = useLocalSearchParams();
  // Mất mạng mà chương đã tải về thì đọc bản trên máy (GM6)
  const fetcher = useCallback(() => getChapter(id).catch(async e => {
    if (e.status) throw e;
    const saved = await loadOfflineChapter(id);
    if (!saved) throw e;
    return saved;
  }), [id]);
  const { data: chapter, error, loading, reload } = useLoad(fetcher);
  const key = useHistoryKey();
  const { user, ready, recordChapterView, exchangeLibrary, authed } = useAuth();
  const signedIn = !!user;
  const userId = user?.id ?? user?.username ?? 'guest';
  const [prefs, setPrefs] = useReaderPrefs(userId);
  const [talk, setTalk] = useState(false);
  const flip = prefs?.comic === 'page';
  const chapterId = chapter?.id;
  useEffect(() => {
    if (chapterId == null || String(chapterId) !== id || chapter?.locked) return;
    // Ghi lượt xem độc lập với yêu cầu tải nội dung.
    recordChapterView(chapterId).catch(() => {});
  }, [chapterId, id, recordChapterView, chapter?.locked]);
  useReadingTimer(!loading && !error && !!chapter && !chapter.locked);
  const tracker = useMemo(() => {
    if (!key || !chapter || chapter.locked || String(chapter.id) !== id) return null;
    let reached = 0;
    let saved = -1;
    let height = 0;
    let content = 0;
    let readAt;
    const sync = () => syncLibrary(key, exchangeLibrary).catch(() => {
      // Tiến độ đã lưu tại máy và sẽ được gửi lại khi app đọc tủ truyện.
    });
    const save = () => {
      if (reached <= saved) return;
      saved = reached;
      readAt ??= Date.now();
      rememberChapter(key, chapter, reached, readAt).catch(console.warn);
      if (saved === 0 || saved === 100) sync();
    };
    const advance = (percent) => {
      if (percent >= 100 && reached < 100) {
        markChapterRead(key, chapter.storyId, chapter.id).catch(console.warn);
        // GM17: lưu chương đã đọc lên server để máy khác thấy
        if (signedIn) syncReadChapters(key, chapter.storyId, authed);
      }
      reached = Math.max(reached, percent);
      // Ghi định kỳ khi cuộn, lưu phần còn lại khi rời màn hình.
      if (reached === 100 || reached >= saved + 5) save();
    };
    const update = (offset) => {
      if (!height || !content) return;
      const range = content - height;
      advance(offset >= range - 1 ? 100 : Math.floor((offset / range) * 100));
    };
    const measure = () => {
      if (chapter.type === 'NOVEL' && chapter.content?.trim()) update(0);
    };
    return {
      save,
      advance,
      flush() {
        save();
        sync();
      },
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
  }, [key, chapter, id, exchangeLibrary, signedIn, authed]);
  useFocusEffect(
    useCallback(() => {
      tracker?.save();
      if (!tracker) return;
      const subscription = AppState.addEventListener('change', (state) => {
        if (state === 'background') tracker.flush();
      });
      return () => {
        subscription.remove();
        tracker.flush();
      };
    }, [tracker]),
  );

  // Đang tải lại (kéo xuống) thì giữ nội dung cũ trên màn hình.
  if (!chapter || String(chapter.id) !== id) return (
    <>
      {error ? <Stack.Screen options={{ headerShown: true, title: 'Đọc truyện' }} /> : null}
      <Status error={error} onRetry={reload} />
    </>
  );

  const go = (chapterId, extra = {}) => router.replace({
    pathname: '/chapter/[id]', params: { id: chapterId, type: chapter.type, ...extra },
  });

  if (chapter.locked) return <LockedChapter chapter={chapter} onUnlocked={reload} go={go} />;

  if (chapter.type === 'NOVEL') {
    return (
      <View style={{ flex: 1 }}>
        <Stack.Screen options={{ headerShown: false }} />
        {ready ? <NovelReader key={JSON.stringify([userId, chapter.id])} userId={userId}
          chapter={chapter} scrollProps={tracker?.scrollProps} go={go} jumpToMark={mark === '1'}
          autoplay={listen === 'next' || listen === 'resume' ? listen : null} sleep={sleep} until={until} /> : <Status />}
      </View>
    );
  }

  return (
    <View className="flex-1">
      <Stack.Screen options={{
        headerShown: true,
        title: `Chương ${chapter.number}: ${chapter.title}`,
        headerRight: () => prefs ? (
          <Pressable accessibilityRole="button" hitSlop={8}
            accessibilityLabel={flip ? 'Chuyển sang cuộn dọc' : 'Chuyển sang lật trang'}
            onPress={() => setPrefs({ comic: flip ? 'scroll' : 'page' })}
            style={{ minWidth: 44, minHeight: 44, alignItems: 'center', justifyContent: 'center' }}>
            <Ionicons name={flip ? 'swap-vertical' : 'swap-horizontal'} size={24} color={tc('#7c16e0')} />
          </Pressable>
        ) : null,
      }} />

      {prefs ? <ComicReader key={chapter.id + prefs.comic} pages={chapter.pages} mode={prefs.comic}
        onProgress={tracker?.advance} onRefresh={reload} refreshing={loading} /> : <Status />}

      {chapter.storyId ? <ChapterComments chapter={chapter} visible={talk} onClose={() => setTalk(false)} /> : null}
      {chapter.previousChapterId || chapter.nextChapterId || chapter.storyId ? (
        <View {...tw('flex-row justify-between border-t border-gray-200 bg-white px-4 pb-8 pt-3')}>
          <View>
            {chapter.previousChapterId ? (
              <Chip label="‹ Chương trước" onPress={() => go(chapter.previousChapterId)} />
            ) : null}
          </View>
          {chapter.storyId ? <Chip label="Bình luận" onPress={() => setTalk(true)} /> : null}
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
