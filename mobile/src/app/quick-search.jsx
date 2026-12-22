import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, FlatList, Keyboard, Pressable, TextInput, View } from 'react-native';
import Text from '../components/ThemedText';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useStories } from '../hooks/useStories';
import { Cover } from '../components/ReadingRow';
import { c as tc } from '../hooks/useTheme';

const purple = '#9000ca';

function Results({ keyword, typing }) {
  const { stories, displayedFilters, loading, error, refresh, loadMore } = useStories(
    keyword ? { keyword } : { sort: 'views', size: 10 },
    { keepPreviousData: true },
  );
  const featured = !displayedFilters?.keyword;
  const pending = typing || loading;
  return (
    <FlatList
      keyboardShouldPersistTaps="handled"
      keyboardDismissMode="on-drag"
      automaticallyAdjustKeyboardInsets
      data={stories}
      keyExtractor={(item) => String(item.id)}
      onEndReached={pending || !keyword || error ? undefined : loadMore}
      ListHeaderComponent={
        featured ? (
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 7, paddingVertical: 10 }}>
            <Ionicons name="trending-up" size={23} color={tc(purple)} />
            <Text accessibilityRole="header" style={{ fontSize: 20, fontWeight: '800', color: tc('#241631') }}>
              Tìm kiếm nổi bật
            </Text>
          </View>
        ) : null
      }
      renderItem={({ item }) => (
        <Pressable
          accessibilityRole="button"
          onPress={() => {
            Keyboard.dismiss();
            router.push('/story/' + item.id);
          }}
          style={{ flexDirection: 'row', alignItems: 'center', gap: 14, paddingVertical: 10 }}
        >
          <Cover story={item} style={{ width: 58, height: 76, borderRadius: 10 }} />
          <View style={{ flex: 1, gap: 5 }}>
            <Text style={{ fontSize: 16, fontWeight: '700' }}>{item.title}</Text>
            <Text style={{ color: tc('#675d71') }}>{item.authorName}</Text>
            {featured ? <Text style={{ color: tc(purple), fontSize: 12 }}>{item.viewCount} lượt xem</Text> : null}
          </View>
          <Ionicons name="chevron-forward" size={18} color={tc(purple)} />
        </Pressable>
      )}
      ListEmptyComponent={
        !pending && !error ? (
          <Text style={{ textAlign: 'center', marginTop: 36 }}>Không tìm thấy truyện phù hợp.</Text>
        ) : null
      }
      ListFooterComponent={
        error && !typing ? (
          <Pressable accessibilityRole="button" onPress={refresh} style={{ minHeight: 48, justifyContent: 'center' }}>
            <Text style={{ color: tc('#ad2031'), padding: 14 }}>{error} Chạm để thử lại.</Text>
          </Pressable>
        ) : pending ? (
          <ActivityIndicator color={tc(purple)} />
        ) : null
      }
    />
  );
}

export default function QuickSearch() {
  const input = useRef(null);
  const [text, setText] = useState('');
  const [keyword, setKeyword] = useState('');
  const query = text.trim();

  function onClose() {
    if (router.canGoBack()) router.back();
    else router.replace('/');
  }

  useEffect(() => {
    const timer = setTimeout(() => setKeyword(query), 300);
    return () => clearTimeout(timer);
  }, [query]);

  return (
    <SafeAreaView edges={['top', 'bottom']} style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <View style={{ flex: 1, width: '100%', maxWidth: 620, alignSelf: 'center', paddingHorizontal: 14 }}>
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 12 }}>
          <View
            style={{
              flexDirection: 'row',
              alignItems: 'center',
              flex: 1,
              gap: 8,
              paddingHorizontal: 14,
              backgroundColor: tc('#f2e6ff'),
              borderRadius: 24,
            }}
          >
            <Ionicons name="search-outline" size={21} color={tc(purple)} />
            <TextInput
              ref={input}
              autoFocus
              autoCorrect={false}
              returnKeyType="search"
              placeholder="Nhập tên truyện..."
              placeholderTextColor={tc('#756482')}
              style={{ flex: 1, height: 48, fontSize: 16, color: tc('#241631') }}
              value={text}
              onChangeText={setText}
              onSubmitEditing={() => setKeyword(query)}
            />
            {text.length > 0 ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Xóa từ khóa"
                style={{ width: 48, height: 48, marginRight: -14, alignItems: 'center', justifyContent: 'center' }}
                onPress={() => {
                  setText('');
                  setKeyword('');
                  input.current?.focus();
                }}
              >
                <Ionicons name="close-circle" size={20} color={tc('#806590')} />
              </Pressable>
            ) : null}
          </View>
          <Pressable
            accessibilityRole="button"
            onPress={onClose}
            style={{ minWidth: 48, minHeight: 48, alignItems: 'center', justifyContent: 'center' }}
          >
            <Text style={{ color: tc(purple), fontSize: 16, fontWeight: '600' }}>Hủy</Text>
          </Pressable>
        </View>
        <Results keyword={keyword} typing={query !== keyword} />
      </View>
    </SafeAreaView>
  );
}
