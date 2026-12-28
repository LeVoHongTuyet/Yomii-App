import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, FlatList, Image, Pressable, TextInput, View } from 'react-native';
import Status from '../../components/Status';
import Text from '../../components/ThemedText';
import * as api from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import { useLoad } from '../../hooks/useLoad';
import { c as tc } from '../../hooks/useTheme';

const ink = '#3f0b52';
const purple = '#8200d9';

function Covers({ covers }) {
  return (
    <View style={{ width: 70, height: 84 }}>
      {[0, 1, 2].map((i) => {
        const uri = covers?.[2 - i];
        return (
          <View key={i} style={{ position: 'absolute', left: (2 - i) * 10, top: i * 3, width: 50, height: 74, borderRadius: 8, overflow: 'hidden',
            backgroundColor: tc(['#e9d5ff', '#dfc5fa', '#cfa8f5'][i]), borderWidth: 1.5, borderColor: tc('#fff') }}>
            {uri ? <Image source={{ uri }} style={{ width: '100%', height: '100%' }} /> : null}
          </View>
        );
      })}
    </View>
  );
}

// GM25: danh sách đọc tự tạo của tôi
export default function ReadingLists() {
  const { user, authed } = useAuth();
  const load = useCallback(() => (user ? authed(api.getReadingLists) : Promise.resolve([])), [user, authed]);
  const { data, error, loading, reload } = useLoad(load);
  const [name, setName] = useState('');
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState('');
  useFocusEffect(useCallback(() => { reload(); }, [reload]));

  if (!user) {
    return (
      <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', padding: 30, gap: 14, backgroundColor: tc('#fffcf8') }}>
        <Stack.Screen options={{ title: 'Danh sách đọc' }} />
        <Ionicons name="albums-outline" size={48} color={tc('#b577bf')} />
        <Text style={{ textAlign: 'center', color: tc('#524959') }}>Đăng nhập để gom truyện thành danh sách của riêng bạn và chia sẻ cho bạn bè.</Text>
        <Pressable accessibilityRole="button" onPress={() => router.push('/login')}
          style={{ minHeight: 48, paddingHorizontal: 24, borderRadius: 24, justifyContent: 'center', backgroundColor: tc(purple) }}>
          <Text style={{ color: '#fff', fontWeight: '800' }}>Đăng nhập</Text>
        </Pressable>
      </View>
    );
  }
  if (!data) return (<><Stack.Screen options={{ title: 'Danh sách đọc' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);

  async function create() {
    const clean = name.trim();
    if (!clean || busy) return;
    setBusy(true);
    setFormError('');
    try {
      const made = await authed(api.createReadingList, { name: clean });
      setName('');
      router.push({ pathname: '/reading-lists/[id]', params: { id: made.id } });
    } catch (e) {
      setFormError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Danh sách đọc' }} />
      <FlatList
        data={data}
        keyExtractor={(item) => String(item.id)}
        contentContainerStyle={{ padding: 16, gap: 10, paddingBottom: 40 }}
        ListHeaderComponent={
          <View style={{ gap: 8, paddingBottom: 6 }}>
            <Text style={{ color: tc('#6b6472') }}>Gom truyện theo ý bạn, vd. “Truyện buồn”, “Đọc cuối tuần”. Bật chia sẻ để gửi link cho bạn bè.</Text>
            <View style={{ flexDirection: 'row', gap: 8 }}>
              <TextInput value={name} onChangeText={setName} maxLength={60} returnKeyType="done" onSubmitEditing={create}
                accessibilityLabel="Tên danh sách mới" placeholder="Tên danh sách mới" placeholderTextColor={tc('#a0869b')}
                style={{ flex: 1, minHeight: 48, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), paddingHorizontal: 12,
                  color: tc(ink), fontSize: 16, backgroundColor: tc('#fff') }} />
              <Pressable accessibilityRole="button" accessibilityLabel="Tạo danh sách" disabled={!name.trim() || busy} onPress={create}
                style={{ minHeight: 48, paddingHorizontal: 18, borderRadius: 14, justifyContent: 'center',
                  backgroundColor: !name.trim() || busy ? tc('#c9b3d6') : tc(purple) }}>
                {busy ? <ActivityIndicator color="#fff" /> : <Text style={{ color: '#fff', fontWeight: '900' }}>Tạo</Text>}
              </Pressable>
            </View>
            {formError ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{formError}</Text> : null}
          </View>
        }
        ListEmptyComponent={<Text style={{ color: tc('#85627c'), textAlign: 'center', padding: 20 }}>Chưa có danh sách nào. Ở trang truyện, bấm biểu tượng danh sách để thêm nhanh.</Text>}
        renderItem={({ item }) => (
          <Pressable accessibilityRole="button" accessibilityLabel={`${item.name}, ${item.count} truyện${item.shared ? ', đang chia sẻ' : ''}`}
            onPress={() => router.push({ pathname: '/reading-lists/[id]', params: { id: item.id } })}
            style={{ flexDirection: 'row', alignItems: 'center', gap: 14, padding: 12, borderRadius: 16, backgroundColor: tc('#ffffff') }}>
            <Covers covers={item.covers} />
            <View style={{ flex: 1, gap: 3 }}>
              <Text numberOfLines={1} style={{ fontSize: 17, fontWeight: '900', color: tc(ink) }}>{item.name}</Text>
              {item.description ? <Text numberOfLines={1} style={{ color: tc('#6b6472') }}>{item.description}</Text> : null}
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
                <Text style={{ color: tc('#85627c'), fontSize: 13 }}>{item.count} truyện</Text>
                {item.shared ? <Ionicons name="link" size={14} color={tc(purple)} accessibilityLabel="Đang chia sẻ" /> : null}
              </View>
            </View>
            <Ionicons name="chevron-forward" size={20} color={tc('#996b96')} />
          </Pressable>
        )}
      />
    </View>
  );
}
