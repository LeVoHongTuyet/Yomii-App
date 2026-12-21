import { useCallback, useMemo, useRef, useState } from 'react';
import { ActivityIndicator, FlatList, Image, Pressable, Text, View } from 'react-native';
import { useLoad } from '../hooks/useLoad';
import { comicLayout, comicProgress, prepareComicPages } from '../services/comicPages';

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

export default function ComicReader({ pages, onProgress }) {
  const [width, setWidth] = useState(0);
  const fetcher = useCallback(() => prepareComicPages(pages, (url) => Image.getSize(url)), [pages]);
  const { data, loading } = useLoad(fetcher);
  const layout = useMemo(() => comicLayout(data ?? [], width), [data, width]);
  const tracking = useRef({ loaded: new Set(), offset: 0, viewport: 0 });

  const publishProgress = () => {
    const { offset, viewport, loaded } = tracking.current;
    onProgress?.(comicProgress(offset, viewport, layout, loaded));
  };

  return (
    <View className="flex-1 bg-black" onLayout={({ nativeEvent }) => {
      tracking.current.viewport = nativeEvent.layout.height;
      setWidth(nativeEvent.layout.width);
    }}>
      {loading ? (
        <ActivityIndicator color="#e1b9ff" style={{ flex: 1 }} accessibilityLabel="Đang chuẩn bị trang truyện" />
      ) : width > 0 ? (
        <FlatList
          data={data}
          keyExtractor={(page) => String(page.number)}
          getItemLayout={(_, index) => layout.rows[index]}
          scrollEventThrottle={100}
          onScroll={({ nativeEvent }) => {
            tracking.current.offset = nativeEvent.contentOffset.y;
            tracking.current.viewport = nativeEvent.layoutMeasurement.height;
            publishProgress();
          }}
          renderItem={({ item, index }) => (
            <Page page={item} height={layout.rows[index].length} onReady={() => {
              tracking.current.loaded.add(index);
              publishProgress();
            }} />
          )}
          ListEmptyComponent={<Text className="mt-10 text-center text-neutral-400">Chương này chưa có ảnh.</Text>}
        />
      ) : null}
    </View>
  );
}
