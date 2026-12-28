import { Ionicons } from '@expo/vector-icons';
import { View } from 'react-native';
import { c as tc } from '../hooks/useTheme';
import Text from './ThemedText';

// GA19: nhãn sự kiện nhân xu đang chạy, hiện ở thẻ điểm danh và nhiệm vụ
export default function EventChip({ multiplier, name }) {
  if (!multiplier || multiplier < 2) return null;
  const label = name ? `${name} · thưởng x${multiplier}` : `Sự kiện thưởng x${multiplier}`;
  return (
    <View accessible accessibilityLabel={label}
      style={{ flexDirection: 'row', alignItems: 'center', alignSelf: 'flex-start', gap: 5, paddingHorizontal: 10, paddingVertical: 4,
        borderRadius: 999, backgroundColor: tc('#ffe3ec') }}>
      <Ionicons name="sparkles" size={13} color={tc('#c2185b')} />
      <Text numberOfLines={1} style={{ fontSize: 12, fontWeight: '800', color: tc('#c2185b') }}>{label}</Text>
    </View>
  );
}
