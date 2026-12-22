import { Pressable, View } from 'react-native';
import Text from './ThemedText';
import { tw } from '../hooks/useTheme';

export default function ChapterList({ chapters, onPress }) {
  if (chapters.length === 0) {
    return <Text {...tw('text-gray-500')}>Chưa có chương nào.</Text>;
  }
  return (
    <View {...tw('overflow-hidden rounded-xl border border-gray-200 bg-white')}>
      {chapters.map((chapter) => (
        <Pressable
          key={chapter.id}
          accessibilityRole="button"
          {...tw('min-h-[48px] justify-center border-b border-gray-100 px-4 py-3 active:bg-gray-50')}
          onPress={() => onPress(chapter)}>
          <Text {...tw('text-base text-gray-900')}>
            Chương {chapter.number}: {chapter.title}
          </Text>
        </Pressable>
      ))}
    </View>
  );
}
