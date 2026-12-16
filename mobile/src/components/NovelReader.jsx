import { ScrollView, Text } from 'react-native';

// Đọc truyện chữ
export default function NovelReader({ content }) {
  return (
    <ScrollView className="flex-1 bg-amber-50" contentContainerClassName="p-5">
      <Text className="text-lg leading-8 text-gray-900">{content || 'Chương này chưa có nội dung.'}</Text>
    </ScrollView>
  );
}
