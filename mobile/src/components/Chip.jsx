import { Pressable, View } from 'react-native';
import Text from './ThemedText';
import { tw } from '../hooks/useTheme';

export default function Chip({ label, active, onPress }) {
  return (
    // Vùng bấm cao 48dp, khung nhìn thấy vẫn nhỏ gọn
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ selected: active }}
      onPress={onPress}
      className="min-h-[48px] min-w-[48px] justify-center">
      <View {...tw(`items-center rounded-full border px-4 py-2 ${active ? 'border-primary bg-primary' : 'border-gray-200 bg-white'}`)}>
        <Text {...tw(`text-sm font-medium ${active ? 'text-white' : 'text-gray-700'}`)}>{label}</Text>
      </View>
    </Pressable>
  );
}
