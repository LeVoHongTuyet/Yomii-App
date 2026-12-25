import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Alert, FlatList, Pressable, View } from 'react-native';
import { Cover } from '../components/ReadingRow';
import Status from '../components/Status';
import Text from '../components/ThemedText';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { storyTypeName } from '../services/storyType';
import { formatCoins } from '../services/wallet';

const purple = '#8200d9';

// GM18: mọi truyện của một tác giả; theo dõi để nhận tin khi tác giả ra truyện mới
export default function Author() {
  const { name } = useLocalSearchParams();
  const authorName = typeof name === 'string' ? name : '';
  const { user, optional, authed } = useAuth();
  const load = useCallback(() => optional(api.getAuthor, authorName), [optional, authorName]);
  const { data, error, loading, reload } = useLoad(load);
  const [follow, setFollow] = useState(null);
  const [busy, setBusy] = useState(false);

  if (!data) return (<><Stack.Screen options={{ title: authorName || 'Tác giả' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);
  const following = follow?.following ?? data.following;
  const followers = follow?.followers ?? data.followers;

  async function toggle() {
    if (!user) return router.push('/login');
    setBusy(true);
    try {
      setFollow(await authed(api.followAuthor, data.name, !following));
    } catch (e) {
      Alert.alert('Chưa cập nhật được', e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: data.name }} />
      <FlatList
        data={data.stories}
        keyExtractor={(item) => String(item.id)}
        contentContainerStyle={{ padding: 16, gap: 10, paddingBottom: 40 }}
        ListHeaderComponent={
          <View style={{ alignItems: 'center', gap: 8, paddingBottom: 14 }}>
            <View style={{ width: 72, height: 72, borderRadius: 36, alignItems: 'center', justifyContent: 'center', backgroundColor: tc('#f1ddfa') }}>
              <Text style={{ fontSize: 30, fontWeight: '900', color: tc(purple) }}>{data.name[0]}</Text>
            </View>
            <Text accessibilityRole="header" style={{ fontSize: 22, fontWeight: '900', color: tc('#3f0b52') }}>{data.name}</Text>
            <Text style={{ color: tc('#6b6472') }}>
              {data.stories.length} truyện · {formatCoins(data.totalViews)} lượt xem · {formatCoins(followers)} người theo dõi
            </Text>
            <Pressable accessibilityRole="button" accessibilityState={{ busy }} disabled={busy} onPress={toggle}
              accessibilityLabel={following ? 'Bỏ theo dõi tác giả' : 'Theo dõi tác giả'}
              style={{ flexDirection: 'row', alignItems: 'center', gap: 6, minHeight: 46, paddingHorizontal: 20, borderRadius: 23,
                borderWidth: 1.5, borderColor: tc(purple), backgroundColor: following ? tc('#f3e4ff') : tc(purple) }}>
              {busy ? <ActivityIndicator color={following ? tc(purple) : '#fff'} />
                : <Ionicons name={following ? 'notifications' : 'notifications-outline'} size={18} color={following ? tc(purple) : '#fff'} />}
              <Text style={{ fontWeight: '800', color: following ? tc(purple) : '#fff' }}>{following ? 'Đang theo dõi' : 'Theo dõi tác giả'}</Text>
            </Pressable>
            <Text style={{ color: tc('#85627c'), fontSize: 12, textAlign: 'center' }}>
              Theo dõi để nhận thông báo khi tác giả có truyện mới.
            </Text>
          </View>
        }
        renderItem={({ item }) => (
          <Pressable accessibilityRole="button" onPress={() => router.push('/story/' + item.id)}
            accessibilityLabel={`${item.title}, ${storyTypeName(item.type)}, ${item.status || ''}`}
            style={{ flexDirection: 'row', gap: 12, padding: 10, borderRadius: 16, backgroundColor: tc('#ffffff') }}>
            <Cover story={item} style={{ width: 62, height: 90, borderRadius: 10 }} />
            <View style={{ flex: 1, gap: 4, justifyContent: 'center' }}>
              <Text numberOfLines={2} style={{ fontWeight: '800', fontSize: 16, color: tc('#3f0b52') }}>{item.title}</Text>
              <Text style={{ color: tc('#6b6472'), fontSize: 13 }}>{storyTypeName(item.type)} · {item.status}</Text>
              <Text style={{ color: tc('#85627c'), fontSize: 12 }}>
                {formatCoins(item.viewCount)} lượt xem{item.categories?.length ? ' · ' + item.categories.map((cat) => cat.name).join(', ') : ''}
              </Text>
            </View>
          </Pressable>
        )}
      />
    </View>
  );
}
