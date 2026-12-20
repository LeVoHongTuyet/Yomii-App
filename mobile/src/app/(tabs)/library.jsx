import { FlatList, Text } from 'react-native';
import ReadingRow from '../../components/ReadingRow';
import { useHistory } from '../../hooks/useHistory';

export default function Library() {
  const { history, hideUnavailable } = useHistory();
  return (
    <FlatList
      data={history}
      contentContainerStyle={{ padding: 14, gap: 12 }}
      keyExtractor={(item) => String(item.storyId)}
      renderItem={({ item }) => <ReadingRow entry={item} onUnavailable={hideUnavailable} />}
      ListEmptyComponent={
        <Text style={{ textAlign: 'center', marginTop: 40 }}>Truyện bạn đã đọc sẽ xuất hiện ở đây.</Text>
      }
    />
  );
}
