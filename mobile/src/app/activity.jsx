import { router, Stack, useLocalSearchParams } from 'expo-router';
import { FlatList, Pressable, Text } from 'react-native';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import Status from '../components/Status';

export default function Activity() {
  const { section } = useLocalSearchParams();
  const favorites = section === 'favorites';
  const { getActivity } = useAuth();
  const { data, error, loading, reload } = useLoad(getActivity);
  return (
    <>
      <Stack.Screen options={{ title: favorites ? 'Truyện yêu thích' : 'Bình luận của tôi' }} />
      {loading || error ? (
        <Status error={error} onRetry={reload} />
      ) : (
        <FlatList
          data={favorites ? data?.favorites : data?.comments}
          contentContainerStyle={{ padding: 16, gap: 10 }}
          keyExtractor={(item, index) => item.storyId + '-' + index}
          renderItem={({ item }) => (
            <Pressable
              accessibilityRole="button"
              style={{ backgroundColor: 'white', borderRadius: 14, padding: 16, gap: 6 }}
              onPress={() => router.push('/story/' + item.storyId)}
            >
              <Text style={{ color: '#7215b3', fontWeight: '700', fontSize: 16 }}>{item.title}</Text>
              <Text style={{ color: '#524959', lineHeight: 22 }}>
                {favorites ? item.author : item.content}
              </Text>
            </Pressable>
          )}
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
