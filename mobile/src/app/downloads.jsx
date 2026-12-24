import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import { useState } from 'react';
import { Alert, FlatList, Pressable, View } from 'react-native';
import { Cover } from '../components/ReadingRow';
import Status from '../components/Status';
import Text from '../components/ThemedText';
import { deleteStoryDownloads, useDownloadIndex } from '../hooks/useDownloads';
import { c as tc } from '../hooks/useTheme';
import { downloadedStories, downloadLabel, formatBytes, totalBytes } from '../services/downloads';

// GM6: truyện đã tải về máy, mở chương để đọc khi không có mạng, xóa để giải phóng dung lượng
export default function Downloads() {
  const [index, reload] = useDownloadIndex();
  const [open, setOpen] = useState(null);
  if (!index) return <Status />;
  const stories = downloadedStories(index);

  function remove(story) {
    Alert.alert('Xóa truyện đã tải?', `${story.title} · ${story.chapters.length} chương · ${formatBytes(story.bytes)}`, [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: () => deleteStoryDownloads(story.id).then(reload)
        .catch(e => Alert.alert('Không xóa được', e.message)) },
    ]);
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Truyện đã tải' }} />
      <FlatList
        data={stories}
        keyExtractor={item => String(item.id)}
        contentContainerStyle={{ padding: 14, gap: 10 }}
        ListHeaderComponent={stories.length ? (
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, padding: 12, borderRadius: 14, backgroundColor: tc('#ddf7ee') }}>
            <Ionicons name="phone-portrait-outline" size={20} color={tc('#13805f')} />
            <Text style={{ flex: 1, color: tc('#13563f') }}>
              Đang dùng {formatBytes(totalBytes(index))} cho {stories.length} truyện. Đọc được cả khi không có mạng.
            </Text>
          </View>
        ) : null}
        renderItem={({ item }) => {
          const expanded = open === item.id;
          return (
            <View style={{ borderRadius: 16, backgroundColor: tc('#ffffff'), overflow: 'hidden' }}>
              <View style={{ flexDirection: 'row', alignItems: 'center' }}>
                <Pressable accessibilityRole="button" accessibilityState={{ expanded }}
                  onPress={() => setOpen(expanded ? null : item.id)}
                  style={{ flex: 1, flexDirection: 'row', alignItems: 'center', gap: 12, padding: 12 }}>
                  <Cover story={item} style={{ width: 48, height: 70, borderRadius: 8 }} />
                  <View style={{ flex: 1, gap: 3 }}>
                    <Text numberOfLines={2} style={{ fontWeight: '800', fontSize: 16, color: tc('#480c40') }}>{item.title}</Text>
                    <Text style={{ color: tc('#85627c') }}>{item.chapters.length} chương · {formatBytes(item.bytes)}</Text>
                  </View>
                  <Ionicons name={expanded ? 'chevron-up' : 'chevron-down'} size={20} color={tc('#85627c')} />
                </Pressable>
                <Pressable accessibilityRole="button" accessibilityLabel={'Xóa bản tải của ' + item.title}
                  onPress={() => remove(item)} style={{ width: 52, alignSelf: 'stretch', alignItems: 'center', justifyContent: 'center' }}>
                  <Ionicons name="trash-outline" size={21} color={tc('#9f2340')} />
                </Pressable>
              </View>
              {expanded && item.chapters.map(c => (
                <Pressable key={c.id} accessibilityRole="button"
                  onPress={() => router.push({ pathname: '/chapter/[id]', params: { id: c.id, type: item.type } })}
                  style={{ minHeight: 48, justifyContent: 'center', paddingHorizontal: 16, borderTopWidth: 1, borderColor: tc('#f1e2eb') }}>
                  <Text numberOfLines={1} style={{ color: tc('#480c40') }}>{downloadLabel(c)}</Text>
                </Pressable>
              ))}
            </View>
          );
        }}
        ListEmptyComponent={
          <View style={{ alignItems: 'center', marginTop: 60, gap: 10, paddingHorizontal: 30 }}>
            <Ionicons name="cloud-download-outline" size={44} color={tc('#c9a9d0')} />
            <Text style={{ color: tc('#85627c'), textAlign: 'center' }}>
              Chưa tải truyện nào. Ở trang truyện, bấm biểu tượng tải về để lưu các chương vào máy.
            </Text>
          </View>
        }
      />
    </View>
  );
}
