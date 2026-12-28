import { Ionicons } from '@expo/vector-icons';
import { View } from 'react-native';
import { c as tc } from '../hooks/useTheme';
import { badgeIcon } from '../services/badges';
import Text from './ThemedText';

// GM27: huy hiệu nhỏ cạnh tên người bình luận (và nhãn VIP nếu đang có gói tháng)
export default function BadgeChip({ comment }) {
  if (!comment?.badge && !comment?.vip) return null;
  return (
    <View importantForAccessibility="no-hide-descendants" style={{ flexDirection: 'row', gap: 4 }}>
      {comment.vip ? (
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 2, paddingHorizontal: 6, paddingVertical: 1, borderRadius: 8, backgroundColor: tc('#fff1c2') }}>
          <Ionicons name="diamond" size={10} color={tc('#b7791f')} />
          <Text style={{ fontSize: 10, fontWeight: '900', color: tc('#8a5a00') }}>VIP</Text>
        </View>
      ) : null}
      {comment.badge ? (
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 3, paddingHorizontal: 6, paddingVertical: 1, borderRadius: 8, backgroundColor: tc('#fff1d6') }}>
          <Ionicons name={badgeIcon(comment.badge)} size={11} color={tc('#d88a16')} />
          <Text style={{ fontSize: 10, fontWeight: '800', color: tc('#7a4700') }}>{comment.badgeTitle}</Text>
        </View>
      ) : null}
    </View>
  );
}
