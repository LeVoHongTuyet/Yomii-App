import { View } from 'react-native';
import Text from './ThemedText';
import { c as tc } from '../hooks/useTheme';
import { reviewBadge } from '../services/writer';

// Nhãn trạng thái duyệt của truyện/chương tác giả
export default function WriterBadge({ review }) {
  const [label, color, bg] = reviewBadge(review);
  return (
    <View style={{ alignSelf: 'flex-start', paddingHorizontal: 9, paddingVertical: 3, borderRadius: 10, backgroundColor: tc(bg) }}>
      <Text style={{ fontSize: 12, fontWeight: '800', color: tc(color) }}>{label}</Text>
    </View>
  );
}
