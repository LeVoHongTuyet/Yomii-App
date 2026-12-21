import { Text, TextInput, View } from 'react-native';

export default function Input({ label, ...props }) {
  return (
    <View className="gap-1">
      {label ? <Text className="text-sm font-medium text-gray-700">{label}</Text> : null}
      <TextInput
        className="min-h-[48px] rounded-xl border border-gray-200 bg-white px-4 py-3 text-base text-gray-900"
        placeholderTextColor="#9ca3af"
        {...props}
      />
    </View>
  );
}
