import { useEffect, useMemo, useRef, useState } from 'react';
import { ActivityIndicator, FlatList, Image, Pressable, Text, View } from 'react-native';
import { comicLayout, comicProgress, comicTarget, prepareComicPages, visiblePage, withPlaceholders } from '../services/comicPages';

function Page({ page, height, onReady }) {
  const [attempt, setAttempt] = useState(0);
  const [status, setStatus] = useState(page.imageUrl ? 'loading' : 'error');
  const failed = status === 'error';
  return (
    <View style={{ height, backgroundColor: '#211d26', alignItems: 'center', justifyContent: 'center' }}>
      {!failed ? (
        <>
          {status === 'loading' && <ActivityIndicator color="#e1b9ff" />}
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
          <Text accessibilityLiveRegion="polite" style={{ color: '#fff', textAlign: 'center' }}>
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
              <Text style={{ color: '#e1b9ff', fontWeight: '700' }}>Thử lại</Text>
            </Pressable>
          )}
        </View>
      )}
    </View>
  );
}

export default function ComicReader({ pages, onProgress, onRefresh, refreshing = false }) {
  // Kéo xuống để tải lại: dựng lại danh sách nên ảnh lỗi cũng được tải lại.
  const [generation, setGeneration] = useState(0);
  return (
    <ComicPages key={generation} pages={pages} onProgress={onProgress} refreshing={refreshing}
      onRefresh={() => {
        setGeneration(value => value + 1);
        onRefresh?.();
      }} />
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
        <ActivityIndicator color="#e1b9ff" style={{ flex: 1 }} accessibilityLabel="Đang chuẩn bị trang truyện" />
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
            <ActivityIndicator color="#e1b9ff" style={{ paddingVertical: 40 }} accessibilityLabel="Đang tải thêm trang" />
          ) : null}
          ListEmptyComponent={<Text className="mt-10 text-center text-neutral-400">Chương này chưa có ảnh.</Text>}
        />
      ) : null}
    </View>
  );
}
