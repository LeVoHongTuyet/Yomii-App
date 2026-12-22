import Text from './ThemedText';
import { c as tc } from '../hooks/useTheme';

// Nhãn cho mục chưa làm xong, thay cho công tắc bấm được mà không có tác dụng
export default function ComingSoon() {
  return (
    <Text
      style={{
        fontSize: 13,
        fontWeight: '600',
        color: tc('#6b6472'),
        backgroundColor: tc('#efeaf3'),
        paddingHorizontal: 10,
        paddingVertical: 4,
        borderRadius: 10,
        overflow: 'hidden',
      }}
    >
      Sắp có
    </Text>
  );
}
