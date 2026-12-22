import { TextInput, View } from 'react-native';
import Text from './ThemedText';
import { c as tc, tw } from '../hooks/useTheme';

export default function Input({ label, ...props }) {
  return (
    <View className="gap-1">
      {label ? <Text {...tw('text-sm font-medium text-gray-700')}>{label}</Text> : null}
      <TextInput
        {...tw('min-h-[48px] rounded-xl border border-gray-200 bg-white px-4 py-3 text-base text-gray-900')}
        placeholderTextColor={tc('#9ca3af')}
        {...props}
      />
    </View>
  );
}
