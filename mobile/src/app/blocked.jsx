import { Ionicons } from '@expo/vector-icons';
import { Stack, useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { Alert, FlatList, Image, Pressable, View } from 'react-native';
import Status from '../components/Status';
import Text from '../components/ThemedText';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';

const ink = '#3f0b52';
const purple = '#8200d9';

// Danh sách người đã chặn trong bình luận, bỏ chặn tại đây
export default function Blocked() {
  const { authed } = useAuth();
  const load = useCallback(() => authed(api.getBlockedUsers), [authed]);
  const { data, error, loading, reload } = useLoad(load);
  const [busy, setBusy] = useState('');
  useFocusEffect(useCallback(() => { reload(); }, [reload]));

  if (!data) return (<><Stack.Screen options={{ title: 'Người đã chặn' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);

  function unblock(item) {
    Alert.alert('Bỏ chặn ' + item.name + '?', 'Bạn sẽ thấy lại bình luận của người này.', [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Bỏ chặn', onPress: async () => {
        setBusy(item.username);
        try {
          await authed(api.unblockUser, item.username);
          reload();
        } catch (e) {
          Alert.alert('Chưa bỏ chặn được', e.message);
        } finally {
          setBusy('');
        }
      } },
    ]);
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Người đã chặn' }} />
      <FlatList
        data={data}
        keyExtractor={(item) => item.username}
        contentContainerStyle={{ padding: 16, gap: 10 }}
        ListHeaderComponent={<Text style={{ color: tc('#6b6472'), paddingBottom: 6 }}>Bạn không thấy bình luận, trả lời của những người này và không nhận thông báo khi họ trả lời bạn.</Text>}
        ListEmptyComponent={<Text style={{ color: tc('#85627c'), textAlign: 'center', padding: 20 }}>Bạn chưa chặn ai. Muốn chặn, bấm nút ba chấm cạnh bình luận.</Text>}
        renderItem={({ item }) => (
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 12, padding: 12, borderRadius: 16, backgroundColor: tc('#fff') }}>
            {item.avatar ? <Image source={{ uri: item.avatar }} style={{ width: 42, height: 42, borderRadius: 21 }} />
              : <Ionicons name="person-circle" size={42} color={tc('#b577bf')} />}
            <View style={{ flex: 1 }}>
              <Text numberOfLines={1} style={{ fontWeight: '800', color: tc(ink) }}>{item.name}</Text>
              <Text numberOfLines={1} style={{ color: tc('#85627c'), fontSize: 13 }}>@{item.username}</Text>
            </View>
            <Pressable accessibilityRole="button" accessibilityLabel={'Bỏ chặn ' + item.name} disabled={busy === item.username}
              onPress={() => unblock(item)}
              style={{ minHeight: 40, paddingHorizontal: 14, borderRadius: 20, justifyContent: 'center', borderWidth: 1, borderColor: tc('#dcc6ea'),
                opacity: busy === item.username ? 0.5 : 1 }}>
              <Text style={{ color: tc(purple), fontWeight: '800' }}>Bỏ chặn</Text>
            </Pressable>
          </View>
        )}
      />
    </View>
  );
}
