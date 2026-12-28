import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Alert, Pressable, Share, Switch, TextInput, View } from 'react-native';
import ListStories from '../../components/ListStories';
import Status from '../../components/Status';
import Text from '../../components/ThemedText';
import * as api from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import { useLoad } from '../../hooks/useLoad';
import { c as tc } from '../../hooks/useTheme';

const ink = '#3f0b52';
const purple = '#8200d9';

// GM25: một danh sách đọc của tôi: đổi tên, mô tả, bật chia sẻ, gỡ truyện, xóa danh sách
export default function ReadingListDetail() {
  const { id } = useLocalSearchParams();
  const { authed } = useAuth();
  const load = useCallback(() => authed(api.getReadingList, id), [authed, id]);
  const { data, error, loading, reload } = useLoad(load);
  const [edit, setEdit] = useState(null);
  const [busy, setBusy] = useState(false);

  if (!data) return (<><Stack.Screen options={{ title: 'Danh sách đọc' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);

  async function save(change) {
    setBusy(true);
    try {
      await authed(api.updateReadingList, data.id, change);
      setEdit(null);
      reload();
    } catch (e) {
      Alert.alert('Chưa lưu được', e.message);
    } finally {
      setBusy(false);
    }
  }

  function share() {
    Share.share({ message: [`${data.name} · ${data.stories.length} truyện`, api.readingListShareUrl(data.code)].join('\n') })
      .catch((e) => Alert.alert('Không thể chia sẻ', e.message));
  }

  function remove(story) {
    authed(api.setInReadingList, data.id, story.id, false).then(reload)
      .catch((e) => Alert.alert('Chưa gỡ được', e.message));
  }

  function destroy() {
    Alert.alert('Xóa danh sách?', `“${data.name}” sẽ bị xóa. Truyện trong đó vẫn còn trên Yomii.`, [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: () => authed(api.deleteReadingList, data.id)
        .then(() => router.back()).catch((e) => Alert.alert('Chưa xóa được', e.message)) },
    ]);
  }

  const header = (
    <View style={{ gap: 10, paddingBottom: 8 }}>
      {edit ? (
        <View style={{ gap: 8 }}>
          <TextInput value={edit.name} onChangeText={(name) => setEdit({ ...edit, name })} maxLength={60}
            accessibilityLabel="Tên danh sách" placeholder="Tên danh sách" placeholderTextColor={tc('#a0869b')}
            style={{ minHeight: 48, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), paddingHorizontal: 12, color: tc(ink), fontSize: 17, fontWeight: '800', backgroundColor: tc('#fff') }} />
          <TextInput value={edit.description} onChangeText={(description) => setEdit({ ...edit, description })} maxLength={300} multiline
            accessibilityLabel="Mô tả" placeholder="Mô tả (không bắt buộc)" placeholderTextColor={tc('#a0869b')}
            style={{ minHeight: 70, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), padding: 12, color: tc(ink), fontSize: 15, textAlignVertical: 'top', backgroundColor: tc('#fff') }} />
          <View style={{ flexDirection: 'row', gap: 8 }}>
            <Pressable accessibilityRole="button" onPress={() => setEdit(null)}
              style={{ flex: 1, minHeight: 46, borderRadius: 23, alignItems: 'center', justifyContent: 'center', borderWidth: 1.5, borderColor: tc(purple) }}>
              <Text style={{ color: tc(purple), fontWeight: '800' }}>Hủy</Text>
            </Pressable>
            <Pressable accessibilityRole="button" disabled={busy || !edit.name.trim()} onPress={() => save({ name: edit.name, description: edit.description })}
              style={{ flex: 1, minHeight: 46, borderRadius: 23, alignItems: 'center', justifyContent: 'center', backgroundColor: tc(purple) }}>
              {busy ? <ActivityIndicator color="#fff" /> : <Text style={{ color: '#fff', fontWeight: '900' }}>Lưu</Text>}
            </Pressable>
          </View>
        </View>
      ) : (
        <View style={{ flexDirection: 'row', alignItems: 'flex-start', gap: 8 }}>
          <View style={{ flex: 1, gap: 4 }}>
            <Text accessibilityRole="header" style={{ fontSize: 22, fontWeight: '900', color: tc(ink) }}>{data.name}</Text>
            {data.description ? <Text style={{ color: tc('#524959'), lineHeight: 21 }}>{data.description}</Text> : null}
            <Text style={{ color: tc('#85627c') }}>{data.stories.length} truyện</Text>
          </View>
          <Pressable accessibilityRole="button" accessibilityLabel="Sửa tên và mô tả"
            onPress={() => setEdit({ name: data.name, description: data.description || '' })}
            style={{ width: 44, height: 44, alignItems: 'center', justifyContent: 'center' }}>
            <Ionicons name="create-outline" size={22} color={tc(purple)} />
          </Pressable>
          <Pressable accessibilityRole="button" accessibilityLabel="Xóa danh sách" onPress={destroy}
            style={{ width: 44, height: 44, alignItems: 'center', justifyContent: 'center' }}>
            <Ionicons name="trash-outline" size={22} color={tc('#b42318')} />
          </Pressable>
        </View>
      )}
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10, padding: 12, borderRadius: 16, backgroundColor: tc('#f6eaff') }}>
        <Ionicons name="link" size={20} color={tc(purple)} />
        <View style={{ flex: 1 }}>
          <Text style={{ fontWeight: '800', color: tc(ink) }}>Chia sẻ bằng link</Text>
          <Text style={{ color: tc('#6b6472'), fontSize: 13 }}>{data.shared ? 'Ai có link đều xem được danh sách này.' : 'Đang riêng tư, chỉ bạn thấy.'}</Text>
        </View>
        <Switch accessibilityLabel="Chia sẻ bằng link" value={data.shared} disabled={busy}
          onValueChange={(shared) => save({ shared })} trackColor={{ true: tc('#c79af0') }} thumbColor={data.shared ? tc(purple) : undefined} />
      </View>
      {data.shared ? (
        <Pressable accessibilityRole="button" onPress={share}
          style={{ minHeight: 46, borderRadius: 23, flexDirection: 'row', gap: 8, alignItems: 'center', justifyContent: 'center', backgroundColor: tc(purple) }}>
          <Ionicons name="arrow-redo" size={18} color="#fff" />
          <Text style={{ color: '#fff', fontWeight: '900' }}>Gửi link danh sách</Text>
        </Pressable>
      ) : null}
    </View>
  );

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: data.name }} />
      <ListStories stories={data.stories} header={header} onRemove={remove}
        empty="Chưa có truyện nào. Ở trang truyện, bấm biểu tượng danh sách để thêm." />
    </View>
  );
}
