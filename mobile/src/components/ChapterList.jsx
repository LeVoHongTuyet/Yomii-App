import { Pressable, Text, View } from 'react-native';

export default function ChapterList({ chapters, onPress }) {
  if (chapters.length === 0) {
    return <Text className="text-gray-500">Chưa có chương nào.</Text>;
  }
  return (
    <View className="overflow-hidden rounded-xl border border-gray-200 bg-white">
      {chapters.map((chapter) => (
        <Pressable
          key={chapter.id}
          accessibilityRole="button"
          className="min-h-[48px] justify-center border-b border-gray-100 px-4 py-3 active:bg-gray-50"
          onPress={() => onPress(chapter)}>
          <Text className="text-base text-gray-900">
            Chương {chapter.number}: {chapter.title}
          </Text>
        </Pressable>
      ))}
    </View>
  );
}
