import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { ActivityIndicator, Alert, FlatList, Pressable, View } from 'react-native';
import Text from '../components/ThemedText';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import Status from '../components/Status';
import { c as tc } from '../hooks/useTheme';

export default function Activity() {
  const { section } = useLocalSearchParams();
  const favorites = section === 'favorites';
  const { getActivity, setFavorite, deleteComment } = useAuth();
  const { data, error, loading, reload } = useLoad(getActivity);
  const [removed, setRemoved] = useState(() => new Set());
  const [busy, setBusy] = useState(null);

  const keyOf = item => (favorites ? 'f' + item.storyId : 'c' + item.commentId);
  const items = (favorites ? data?.favorites : data?.comments)?.filter(item => !removed.has(keyOf(item)));

  async function run(item, action) {
    const key = keyOf(item);
    setBusy(key);
    try {
      await action();
      setRemoved(prev => new Set(prev).add(key));
    } catch (e) {
      Alert.alert('Không thực hiện được', e.message);
    } finally {
      setBusy(null);
    }
  }

  function unfavorite(item) {
    Alert.alert('Bỏ yêu thích?', `"${item.title}" sẽ bị gỡ khỏi danh sách yêu thích.`, [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Bỏ yêu thích', style: 'destructive', onPress: () => run(item, () => setFavorite(item.storyId, false)) },
    ]);
  }

  function removeComment(item) {
    Alert.alert('Xóa bình luận?', item.content, [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: () => run(item, () => deleteComment(item.commentId)) },
    ]);
  }

  return (
    <>
      <Stack.Screen options={{ title: favorites ? 'Truyện yêu thích' : 'Bình luận của tôi' }} />
      {loading || error ? (
        <Status error={error} onRetry={reload} />
      ) : (
        <FlatList
          data={items}
          contentContainerStyle={{ padding: 16, gap: 10 }}
          keyExtractor={keyOf}
          renderItem={({ item }) => {
            const working = busy === keyOf(item);
            return (
              <View style={{ backgroundColor: tc('#ffffff'), borderRadius: 14, flexDirection: 'row', alignItems: 'center' }}>
                <Pressable
                  accessibilityRole="button"
                  style={{ flex: 1, padding: 16, gap: 6 }}
                  onPress={() => router.push('/story/' + item.storyId)}
                >
                  <Text style={{ color: tc('#7215b3'), fontWeight: '700', fontSize: 16 }}>{item.title}</Text>
                  <Text style={{ color: tc('#524959'), lineHeight: 22 }}>
                    {favorites ? item.author : item.content}
                  </Text>
                  {!favorites && item.hidden && (
                    <Text style={{ color: tc('#9f2340'), fontSize: 12, fontWeight: '700' }}>Đã bị ẩn · chỉ bạn thấy</Text>
                  )}
                </Pressable>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={favorites ? `Bỏ yêu thích ${item.title}` : 'Xóa bình luận'}
                  disabled={!!busy}
                  hitSlop={6}
                  onPress={() => (favorites ? unfavorite(item) : removeComment(item))}
                  style={{ width: 52, alignSelf: 'stretch', alignItems: 'center', justifyContent: 'center' }}
                >
                  {working ? (
                    <ActivityIndicator color={tc('#7215b3')} />
                  ) : (
                    <Ionicons name={favorites ? 'heart' : 'trash-outline'} size={22}
                      color={favorites ? tc('#e0457b') : tc('#85627c')} />
                  )}
                </Pressable>
              </View>
            );
          }}
          ListEmptyComponent={
            <Text style={{ textAlign: 'center', marginTop: 40 }}>
              {favorites ? 'Bạn chưa có truyện yêu thích.' : 'Bạn chưa có bình luận nào.'}
            </Text>
          }
        />
      )}
    </>
  );
}
