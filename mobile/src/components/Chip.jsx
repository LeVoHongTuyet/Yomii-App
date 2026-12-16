import { Pressable, Text } from 'react-native';

export default function Chip({ label, active = false, onPress }) {
  return (
    <Pressable
      onPress={onPress}
      className={`rounded-full border px-4 py-2 ${active ? 'border-primary bg-primary' : 'border-gray-200 bg-white'}`}>
      <Text className={`text-sm font-medium ${active ? 'text-white' : 'text-gray-700'}`}>{label}</Text>
    </Pressable>
  );
}
