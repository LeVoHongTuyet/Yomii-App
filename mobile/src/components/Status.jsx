import { ActivityIndicator, Pressable, View } from 'react-native';
import Text from './ThemedText';
import { c as tc, tw } from '../hooks/useTheme';

// Vòng quay khi đang tải, hoặc thông báo lỗi kèm nút thử lại
export default function Status({ error, onRetry }) {
  return (
    <View className="flex-1 items-center justify-center p-6">
      {error ? (
        <Pressable accessibilityRole="button" {...tw('rounded-xl bg-red-50 p-4')} onPress={onRetry}>
          <Text {...tw('text-center text-red-700')}>{error}</Text>
          <Text {...tw('mt-2 text-center font-semibold text-red-700')}>Chạm để thử lại</Text>
        </Pressable>
      ) : (
        <ActivityIndicator size="large" color={tc('#7c16e0')} />
      )}
    </View>
  );
}
