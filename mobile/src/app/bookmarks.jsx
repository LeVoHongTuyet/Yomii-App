import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { Alert, FlatList, Pressable, View } from 'react-native';
import Status from '../components/Status';
import Text from '../components/ThemedText';
import { useAuth } from '../hooks/useAuth';
import { loadBookmarks, removeBookmark, syncBookmarks } from '../hooks/useNarration';
import { c as tc } from '../hooks/useTheme';
import { timeAgo } from '../services/timeAgo';

// GM5: các dấu trang (vị trí trong chương truyện chữ, kèm ghi chú) lưu trên máy
export default function Bookmarks() {
  const { user, authed } = useAuth();
  const userId = user?.id ?? user?.username ?? 'guest';
  const [state, setState] = useState({ list: null, error: '' });
  const load = useCallback(() => {
    let live = true;
    const show = () => loadBookmarks(userId)
      .then(list => { if (live) setState({ list, error: '' }); })
      .catch(e => { if (live) setState({ list: null, error: e.message }); });
    // GM17: dấu trang đặt trên máy khác cũng hiện ở đây
    show().then(() => user && syncBookmarks(userId, authed)).then(() => user && show());
    return () => { live = false; };
  }, [userId, user, authed]);
  useFocusEffect(load);

  function remove(item) {
    Alert.alert('Bỏ dấu trang?', item.storyTitle + ' · ' + item.chapterLabel, [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Bỏ dấu trang', style: 'destructive', onPress: () => removeBookmark(item.key).then(() => user && syncBookmarks(userId, authed)).then(load).catch(e => Alert.alert('Không bỏ được', e.message)) },
    ]);
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Dấu trang' }} />
      {!state.list ? <Status error={state.error} onRetry={load} /> : (
        <FlatList
          data={state.list}
          keyExtractor={item => item.key}
          contentContainerStyle={{ padding: 14, gap: 10 }}
          renderItem={({ item }) => (
            <View style={{ flexDirection: 'row', borderRadius: 16, backgroundColor: tc('#ffffff') }}>
              <Pressable accessibilityRole="button" style={{ flex: 1, padding: 14, gap: 4 }}
                accessibilityLabel={`Mở dấu trang ${item.storyTitle}, ${item.chapterLabel}`}
                onPress={() => router.push({ pathname: '/chapter/[id]', params: { id: item.chapterId, type: 'NOVEL', mark: '1' } })}>
                <Text numberOfLines={1} style={{ fontWeight: '800', fontSize: 16, color: tc('#7215b3') }}>{item.storyTitle}</Text>
                <Text numberOfLines={1} style={{ color: tc('#480c40') }}>{item.chapterLabel}</Text>
                {!!item.note && (
                  <View style={{ flexDirection: 'row', gap: 6, marginTop: 4 }}>
                    <Ionicons name="create-outline" size={16} color={tc('#b5650d')} />
                    <Text style={{ flex: 1, color: tc('#524959'), fontStyle: 'italic' }}>{item.note}</Text>
                  </View>
                )}
                {!!item.markedAt && <Text style={{ color: tc('#a0869b'), fontSize: 12 }}>{timeAgo(new Date(item.markedAt).toISOString())}</Text>}
              </Pressable>
              <Pressable accessibilityRole="button" accessibilityLabel="Bỏ dấu trang" onPress={() => remove(item)}
                style={{ width: 52, alignItems: 'center', justifyContent: 'center' }}>
                <Ionicons name="bookmark" size={22} color={tc('#b5650d')} />
              </Pressable>
            </View>
          )}
          ListEmptyComponent={
            <View style={{ alignItems: 'center', marginTop: 60, gap: 10, paddingHorizontal: 30 }}>
              <Ionicons name="bookmarks-outline" size={44} color={tc('#c9a9d0')} />
              <Text style={{ color: tc('#85627c'), textAlign: 'center' }}>
                Chưa có dấu trang. Khi đọc truyện chữ, bấm biểu tượng dấu trang ở trên cùng để lưu chỗ đang đọc.
              </Text>
            </View>
          }
        />
      )}
    </View>
  );
}
