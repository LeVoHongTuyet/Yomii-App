import { useEffect, useMemo, useRef, useState } from 'react';
import { ActivityIndicator, FlatList, Image, Pressable, View } from 'react-native';
import Text from './ThemedText';
import { COMIC_AHEAD, comicLayout, comicProgress, comicTarget, prepareComicPages, visiblePage, withPlaceholders } from '../services/comicPages';
import { comicPageProgress } from '../services/readerPrefs';
import { c as tc } from '../hooks/useTheme';

function Page({ page, height, onReady }) {
  const [attempt, setAttempt] = useState(0);
  const [status, setStatus] = useState(page.imageUrl ? 'loading' : 'error');
  const failed = status === 'error';
  return (
    <View style={{ height, backgroundColor: tc('#211d26'), alignItems: 'center', justifyContent: 'center' }}>
      {!failed ? (
        <>
          {status === 'loading' && <ActivityIndicator color={tc('#e1b9ff')} />}
          <Image
            key={attempt}
            source={{ uri: page.imageUrl }}
            accessibilityLabel={`Trang ${page.number}`}
            style={{ position: 'absolute', width: '100%', height: '100%' }}
            resizeMode="contain"
            fadeDuration={0}
            onLoad={() => {
              setStatus('ready');
              onReady();
            }}
            onError={() => setStatus('error')}
          />
        </>
      ) : (
        <View style={{ alignItems: 'center', gap: 12, padding: 14 }}>
          <Text accessibilityLiveRegion="polite" style={{ color: tc('#fff'), textAlign: 'center' }}>
            Không tải được trang {page.number}
          </Text>
          {page.imageUrl && (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`Thử lại trang ${page.number}`}
              onPress={() => {
                setStatus('loading');
                setAttempt((value) => value + 1);
              }}
              style={{ minHeight: 48, paddingHorizontal: 16, justifyContent: 'center' }}
            >
              <Text style={{ color: tc('#e1b9ff'), fontWeight: '700' }}>Thử lại</Text>
            </Pressable>
          )}
        </View>
      )}
    </View>
  );
}

// mode: 'scroll' cuộn dọc, 'page' lật trang ngang.
export default function ComicReader({ pages, mode = 'scroll', onProgress, onRefresh, refreshing = false }) {
  // Kéo xuống để tải lại: dựng lại danh sách nên ảnh lỗi cũng được tải lại.
  const [generation, setGeneration] = useState(0);
  if (mode === 'page') return <ComicFlip pages={pages} onProgress={onProgress} />;
  return (
    <ComicPages key={generation} pages={pages} onProgress={onProgress} refreshing={refreshing}
      onRefresh={() => {
        setGeneration(value => value + 1);
        onRefresh?.();
      }} />
  );
}

// Lật trang: mỗi trang chiếm trọn màn hình, vuốt ngang để sang trang. Tải trước COMIC_AHEAD trang kế tiếp.
function ComicFlip({ pages, onProgress }) {
  const [size, setSize] = useState(null);
  const [index, setIndex] = useState(0);
  const current = useRef(0);
  const loaded = useRef(new Set());
  useEffect(() => {
    pages.slice(index, index + COMIC_AHEAD + 1)
      .forEach(page => page.imageUrl && Image.prefetch(page.imageUrl).catch(() => {}));
  }, [pages, index]);
  const publish = () => onProgress?.(
    comicPageProgress(current.current, pages.length, loaded.current.has(pages.length - 1)));

  return (
    <View className="flex-1 bg-black" onLayout={({ nativeEvent: { layout } }) =>
      setSize(previous => previous?.width === layout.width && previous?.height === layout.height
        ? previous : { width: layout.width, height: layout.height })}>
      {size && (
        <FlatList
          key={size.width}
          data={pages}
          horizontal
          pagingEnabled
          showsHorizontalScrollIndicator={false}
          initialNumToRender={2}
          windowSize={5}
          keyExtractor={(page) => String(page.number)}
          getItemLayout={(_, i) => ({ length: size.width, offset: size.width * i, index: i })}
          onMomentumScrollEnd={({ nativeEvent }) => {
            const next = Math.round(nativeEvent.contentOffset.x / size.width);
            if (next === current.current) return;
            current.current = next;
            setIndex(next);
            publish();
          }}
          renderItem={({ item, index: i }) => (
            <View style={{ width: size.width }}>
              <Page page={item} height={size.height} onReady={() => {
                loaded.current.add(i);
                if (i === current.current) publish();
              }} />
            </View>
          )}
          ListEmptyComponent={<Text className="mt-10 text-center text-neutral-400">Chương này chưa có ảnh.</Text>}
        />
      )}
      {pages.length > 0 && (
        <View pointerEvents="none" accessibilityLiveRegion="polite"
          style={{ position: 'absolute', bottom: 14, alignSelf: 'center', paddingHorizontal: 14, paddingVertical: 6,
            borderRadius: 16, backgroundColor: tc('#000000aa') }}>
          <Text style={{ color: tc('#fff'), fontWeight: '700' }}>Trang {index + 1} / {pages.length}</Text>
        </View>
      )}
    </View>
  );
}

function ComicPages({ pages, onProgress, onRefresh, refreshing }) {
  const [width, setWidth] = useState(0);
  const [ready, setReady] = useState([]);
  const [target, setTarget] = useState(() => comicTarget(0, 0, pages.length));
  const busy = useRef(false);
  const mounted = useRef(true);
  useEffect(() => () => { mounted.current = false; }, []);
  useEffect(() => {
    const end = Math.min(pages.length, target);
    if (busy.current || ready.length >= end) return;
    busy.current = true;
    const batch = pages.slice(ready.length, end);
    batch.forEach(page => page.imageUrl && Image.prefetch(page.imageUrl).catch(() => {}));
    prepareComicPages(batch, (url) => Image.getSize(url)).then(prepared => {
      busy.current = false;
      if (mounted.current) setReady(previous => previous.concat(prepared));
    });
  }, [pages, ready.length, target]);
  const layout = useMemo(() => comicLayout(ready, width), [ready, width]);
  const whole = useMemo(() => comicLayout(withPlaceholders(ready, pages.length), width), [ready, pages.length, width]);
  const tracking = useRef({ loaded: new Set(), offset: 0, viewport: 0 });

  const publishProgress = () => {
    const { offset, viewport, loaded } = tracking.current;
    onProgress?.(comicProgress(offset, viewport, whole, loaded));
  };

  const waiting = pages.length > 0 && ready.length === 0;
  return (
    <View className="flex-1 bg-black" onLayout={({ nativeEvent }) => {
      tracking.current.viewport = nativeEvent.layout.height;
      setWidth(nativeEvent.layout.width);
    }}>
      {waiting ? (
        <ActivityIndicator color={tc('#e1b9ff')} style={{ flex: 1 }} accessibilityLabel="Đang chuẩn bị trang truyện" />
      ) : width > 0 ? (
        <FlatList
          data={ready}
          keyExtractor={(page) => String(page.number)}
          getItemLayout={(_, index) => layout.rows[index]}
          scrollEventThrottle={100}
          refreshing={refreshing}
          onRefresh={onRefresh}
          onScroll={({ nativeEvent }) => {
            const offset = nativeEvent.contentOffset.y;
            const viewport = nativeEvent.layoutMeasurement.height;
            tracking.current.offset = offset;
            tracking.current.viewport = viewport;
            const next = comicTarget(target, visiblePage(layout, offset, viewport), pages.length);
            if (next !== target) setTarget(next);
            publishProgress();
          }}
          renderItem={({ item, index }) => (
            <Page page={item} height={layout.rows[index].length} onReady={() => {
              tracking.current.loaded.add(index);
              publishProgress();
            }} />
          )}
          ListFooterComponent={ready.length < pages.length ? (
            <ActivityIndicator color={tc('#e1b9ff')} style={{ paddingVertical: 40 }} accessibilityLabel="Đang tải thêm trang" />
          ) : null}
          ListEmptyComponent={<Text className="mt-10 text-center text-neutral-400">Chương này chưa có ảnh.</Text>}
        />
      ) : null}
    </View>
  );
}
