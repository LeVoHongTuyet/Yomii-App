import { Pressable, Text, View } from 'react-native';

export default function Chip({ label, active, onPress }) {
  return (
    // Vùng bấm cao 48dp, khung nhìn thấy vẫn nhỏ gọn
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ selected: active }}
      onPress={onPress}
      className="min-h-[48px] min-w-[48px] justify-center">
      <View className={`items-center rounded-full border px-4 py-2 ${active ? 'border-primary bg-primary' : 'border-gray-200 bg-white'}`}>
        <Text className={`text-sm font-medium ${active ? 'text-white' : 'text-gray-700'}`}>{label}</Text>
      </View>
    </Pressable>
  );
}
