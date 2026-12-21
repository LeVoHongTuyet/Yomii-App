import { Image, Pressable, Text, View } from 'react-native';

import { storyTypeName } from '../services/storyType';

export default function StoryCard({ story, onPress }) {
  return (
    // Mỗi hàng 2 truyện
    <Pressable accessibilityRole="button" className="mb-5 w-[48%] active:opacity-70" onPress={onPress}>
      {story.coverImage ? (
        <Image source={{ uri: story.coverImage }} className="aspect-[2/3] w-full rounded-xl bg-gray-200" />
      ) : (
        <View className="aspect-[2/3] w-full items-center justify-center rounded-xl bg-violet-100">
          <Text className="text-3xl font-bold text-violet-400">{story.title?.charAt(0)}</Text>
        </View>
      )}
      <Text className="mt-2 text-[15px] font-semibold text-gray-900" numberOfLines={2}>{story.title}</Text>
      <Text className="mt-0.5 text-xs text-gray-500">
        {storyTypeName(story.type)}
        {story.hasChapters ? '' : ' · Truyện ngắn'}
      </Text>
    </Pressable>
  );
}
