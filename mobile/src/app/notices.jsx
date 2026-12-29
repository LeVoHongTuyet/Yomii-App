import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useFocusEffect } from 'expo-router';
import { useCallback, useRef } from 'react';
import { FlatList, Pressable, View } from 'react-native';
import Status from '../components/Status';
import Text from '../components/ThemedText';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { noticeIcon } from '../services/community';
import { timeAgo } from '../services/timeAgo';

// GM11: hộp thư thông báo trong app. Mở màn hình là đánh dấu đã đọc hết; tin chưa đọc vẫn được tô nổi lần này.
export default function Notices() {
  const { user, getNotices, readNotices } = useAuth();
  const { data, error, loading, reload } = useLoad(getNotices);
  const marked = useRef(false);
  useFocusEffect(useCallback(() => {
    if (!data?.unread || marked.current) return;
    marked.current = true;
    readNotices().catch(() => { marked.current = false; });
  }, [data, readNotices]));

  if (!user) {
    return (
      <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', padding: 30, gap: 14, backgroundColor: tc('#fffcf8') }}>
        <Stack.Screen options={{ title: 'Thông báo' }} />
        <Ionicons name="notifications-outline" size={48} color={tc('#b577bf')} />
        <Text style={{ textAlign: 'center', color: tc('#524959') }}>Đăng nhập để nhận thông báo chương mới và kết quả báo cáo.</Text>
        <Pressable accessibilityRole="button" onPress={() => router.push('/login')}
          style={{ minHeight: 48, paddingHorizontal: 24, borderRadius: 24, justifyContent: 'center', backgroundColor: tc('#8200d9') }}>
          <Text style={{ color: '#fff', fontWeight: '800' }}>Đăng nhập</Text>
        </Pressable>
      </View>
    );
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Thông báo' }} />
      {loading || (error && !data) ? <Status error={error} onRetry={reload} /> : (
        <FlatList
          data={data.items}
          keyExtractor={item => String(item.id)}
          contentContainerStyle={{ padding: 12, gap: 8 }}
          onRefresh={reload}
          refreshing={false}
          renderItem={({ item }) => (
            <Pressable accessibilityRole="button" disabled={!item.storyId && item.kind !== 'PAYMENT' && item.kind !== 'WRITER'}
              accessibilityLabel={(item.read ? '' : 'Chưa đọc, ') + item.title + '. ' + (item.body || '')}
              onPress={() => router.push(item.kind === 'PAYMENT' ? '/wallet/history'
                : item.kind === 'WRITER' ? (item.storyId ? '/writer/story/' + item.storyId : '/writer') : '/story/' + item.storyId)}
              style={{ flexDirection: 'row', gap: 12, padding: 14, borderRadius: 16,
                backgroundColor: item.read ? tc('#ffffff') : tc('#f3e4ff') }}>
              <View style={{ width: 42, height: 42, borderRadius: 21, alignItems: 'center', justifyContent: 'center', backgroundColor: tc('#ead7f6') }}>
                <Ionicons name={noticeIcon(item.kind)} size={21} color={tc('#7019bc')} />
              </View>
              <View style={{ flex: 1, gap: 3 }}>
                <Text style={{ fontWeight: '800', fontSize: 15, color: tc('#480c40') }}>{item.title}</Text>
                {!!item.body && <Text style={{ color: tc('#524959'), lineHeight: 20 }}>{item.body}</Text>}
                {!!timeAgo(item.createdAt) && <Text style={{ color: tc('#a0869b'), fontSize: 12 }}>{timeAgo(item.createdAt)}</Text>}
              </View>
              {!item.read && <View style={{ width: 10, height: 10, borderRadius: 5, marginTop: 6, backgroundColor: tc('#e0245e') }} />}
            </Pressable>
          )}
          ListEmptyComponent={
            <View style={{ alignItems: 'center', marginTop: 60, gap: 10 }}>
              <Ionicons name="mail-open-outline" size={44} color={tc('#c9a9d0')} />
              <Text style={{ color: tc('#85627c') }}>Chưa có thông báo nào.</Text>
            </View>
          }
        />
      )}
    </View>
  );
}
