import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import { FlatList, Pressable, View } from 'react-native';
import { c as tc } from '../hooks/useTheme';
import { storyTypeName } from '../services/storyType';
import { Cover } from './ReadingRow';
import Text from './ThemedText';

// GM25: các truyện trong một danh sách đọc. onRemove có thì hiện nút gỡ (chỉ chủ danh sách)
export default function ListStories({ stories, header, onRemove, empty }) {
  return (
    <FlatList
      data={stories}
      keyExtractor={(item) => String(item.id)}
      contentContainerStyle={{ padding: 16, gap: 10, paddingBottom: 40 }}
      ListHeaderComponent={header}
      ListEmptyComponent={<Text style={{ color: tc('#85627c'), textAlign: 'center', padding: 20 }}>{empty}</Text>}
      renderItem={({ item }) => (
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4, borderRadius: 16, backgroundColor: tc('#ffffff') }}>
          <Pressable accessibilityRole="button" onPress={() => router.push('/story/' + item.id)}
            accessibilityLabel={`${item.title}, ${storyTypeName(item.type)}`}
            style={{ flex: 1, flexDirection: 'row', gap: 12, padding: 10 }}>
            <Cover story={item} style={{ width: 58, height: 84, borderRadius: 10 }} />
            <View style={{ flex: 1, gap: 4, justifyContent: 'center' }}>
              <Text numberOfLines={2} style={{ fontWeight: '800', fontSize: 16, color: tc('#3f0b52') }}>{item.title}</Text>
              <Text numberOfLines={1} style={{ color: tc('#6b6472'), fontSize: 13 }}>
                {[item.authorName, storyTypeName(item.type), item.status].filter(Boolean).join(' · ')}
              </Text>
            </View>
          </Pressable>
          {onRemove ? (
            <Pressable accessibilityRole="button" accessibilityLabel={`Gỡ ${item.title} khỏi danh sách`} onPress={() => onRemove(item)}
              style={{ width: 48, height: 48, alignItems: 'center', justifyContent: 'center' }}>
              <Ionicons name="remove-circle-outline" size={24} color={tc('#b42318')} />
            </Pressable>
          ) : null}
        </View>
      )}
    />
  );
}
