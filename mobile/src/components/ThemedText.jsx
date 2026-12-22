import { createContext, useContext } from 'react';
import { Text as NativeText } from 'react-native';
import { c, isDark } from '../hooks/useTheme';

// Chữ của React Native mặc định màu đen, ở chế độ tối sẽ không đọc được.
// Text này thêm màu mặc định theo giao diện (sáng: đen như cũ, tối: gần trắng).
// Chữ lồng bên trong chữ khác vẫn kế thừa màu của chữ ngoài. Chữ dùng className: ở giao diện sáng giữ
// nguyên màu của class; ở giao diện tối màu class đã được tw() đổi thành style nên đặt màu mặc định trước.
const InsideText = createContext(false);
const TEXT_COLOR_CLASS = /(^|\s)text-(primary|white|black|[a-z]+-\d+)(\s|$)/;

export default function Text({ style, className, ...props }) {
  const inside = useContext(InsideText);
  if (inside) return <NativeText style={style} className={className} {...props} />;
  // Lớp màu chữ còn lại sau tw() (primary, white…) thì giữ, không đè màu mặc định
  if (className && (!isDark() || TEXT_COLOR_CLASS.test(className))) {
    return <NativeText style={style} className={className} {...props} />;
  }
  return (
    <InsideText.Provider value>
      <NativeText style={[{ color: c('#000000') }, style]} className={className} {...props} />
    </InsideText.Provider>
  );
}
