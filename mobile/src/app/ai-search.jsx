import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import { useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, TextInput, View } from 'react-native';
import Text from '../components/ThemedText';
import { Cover } from '../components/ReadingRow';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';
import { storyTypeName } from '../services/storyType';

const ink = '#3f0b52';
const purple = '#7b2bd0';
const examples = ['Truyện buồn về nông dân nghèo', 'Truyện tranh phiêu lưu nhẹ nhàng', 'Truyện ngắn đọc trong 10 phút, đã hoàn thành'];

// AI3: tìm truyện bằng mô tả thay cho việc tự chọn bộ lọc
export default function AiSearch() {
  const { user, authed } = useAuth();
  const [query, setQuery] = useState('');
  const [state, setState] = useState({});

  async function search(text = query) {
    const q = text.trim();
    if (q.length < 3 || state.busy) return;
    setQuery(q);
    setState({ busy: true });
    try {
      setState({ result: await authed(api.findStories, q) });
    } catch (e) {
      setState({ error: e.message || 'Chưa tìm được, thử lại sau nhé.' });
    }
  }

  const matches = state.result?.matches || [];
  return (
    <View style={{ flex: 1, backgroundColor: tc('#fdf8fc') }}>
      <Stack.Screen options={{ title: 'Tìm bằng mô tả' }} />
      <FlatList data={matches} keyExtractor={item => String(item.story.id)} keyboardShouldPersistTaps="handled"
        contentContainerStyle={{ padding: 16, gap: 12 }}
        ListHeaderComponent={<View style={{ gap: 12 }}>
          <Text style={{ color: tc('#6d4f74'), lineHeight: 21 }}>
            Mô tả truyện bạn muốn đọc: thể loại, cảm xúc, độ dài, đã hoàn thành chưa… AI sẽ chọn trong kho truyện Yomii.
          </Text>
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6, paddingLeft: 14, borderRadius: 24,
            borderWidth: 1, borderColor: tc('#e4cdde'), backgroundColor: tc('#fff') }}>
            <Ionicons name="sparkles" size={18} color={tc(purple)} />
            <TextInput value={query} onChangeText={setQuery} maxLength={200} placeholder="Ví dụ: truyện hài, nhẹ nhàng, đã hoàn thành"
              placeholderTextColor={tc('#a58aa0')} accessibilityLabel="Mô tả truyện muốn tìm" returnKeyType="search"
              onSubmitEditing={() => search()} style={{ flex: 1, minHeight: 48, color: tc(ink), fontSize: 16 }} />
            <Pressable accessibilityRole="button" accessibilityLabel="Tìm" disabled={query.trim().length < 3 || state.busy} onPress={() => search()}
              style={{ minHeight: 40, paddingHorizontal: 16, marginRight: 4, borderRadius: 20, justifyContent: 'center',
                backgroundColor: query.trim().length >= 3 ? tc(purple) : tc('#cdb7dc') }}>
              <Text style={{ color: '#fff', fontWeight: '800' }}>Tìm</Text>
            </Pressable>
          </View>
          {!user && <Pressable accessibilityRole="button" onPress={() => router.push('/login')}>
            <Text style={{ color: tc(purple), fontWeight: '700' }}>Đăng nhập để dùng tìm kiếm bằng AI →</Text>
          </Pressable>}
          {!state.result && !state.busy && <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
            {examples.map(e => (
              <Pressable key={e} accessibilityRole="button" onPress={() => search(e)}
                style={{ paddingHorizontal: 12, paddingVertical: 8, borderRadius: 16, backgroundColor: tc('#f3e7ff') }}>
                <Text style={{ color: tc(purple), fontWeight: '700' }}>{e}</Text>
              </Pressable>
            ))}
          </View>}
          {state.busy && <View style={{ flexDirection: 'row', gap: 8, alignItems: 'center' }} accessibilityLiveRegion="polite">
            <ActivityIndicator color={tc(purple)} /><Text style={{ color: tc(ink) }}>AI đang chọn truyện…</Text>
          </View>}
          {!!state.error && <Text style={{ color: tc('#c0392b') }}>{state.error}</Text>}
          {state.result && !matches.length && <Text style={{ color: tc(ink) }}>Chưa có truyện nào hợp mô tả này. Thử mô tả khác nhé.</Text>}
        </View>}
        renderItem={({ item }) => (
          <Pressable accessibilityRole="button" onPress={() => router.push(`/story/${item.story.id}`)}
            accessibilityLabel={`${item.story.title}. ${item.reason}`}
            style={{ flexDirection: 'row', gap: 12, padding: 10, borderRadius: 16, backgroundColor: tc('#fff'),
              borderWidth: 1, borderColor: tc('#f0e2ec') }}>
            <Cover story={item.story} style={{ width: 64, height: 92, borderRadius: 10 }} />
            <View style={{ flex: 1, gap: 3 }}>
              <Text numberOfLines={2} style={{ color: tc(ink), fontWeight: '800', fontSize: 16 }}>{item.story.title}</Text>
              <Text style={{ color: tc('#85627c'), fontSize: 13 }}>
                {[item.story.authorName, storyTypeName(item.story.type), item.story.status].filter(Boolean).join(' · ')}
              </Text>
              {!!item.reason && <Text style={{ color: tc('#5a3d63'), lineHeight: 20 }}>✨ {item.reason}</Text>}
            </View>
          </Pressable>
        )} />
    </View>
  );
}
