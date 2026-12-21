import { ActivityIndicator, Pressable, Text, View } from 'react-native';

// Vòng quay khi đang tải, hoặc thông báo lỗi kèm nút thử lại
export default function Status({ error, onRetry }) {
  return (
    <View className="flex-1 items-center justify-center p-6">
      {error ? (
        <Pressable accessibilityRole="button" className="rounded-xl bg-red-50 p-4" onPress={onRetry}>
          <Text className="text-center text-red-700">{error}</Text>
          <Text className="mt-2 text-center font-semibold text-red-700">Chạm để thử lại</Text>
        </Pressable>
      ) : (
        <ActivityIndicator size="large" color="#7c16e0" />
      )}
    </View>
  );
}
