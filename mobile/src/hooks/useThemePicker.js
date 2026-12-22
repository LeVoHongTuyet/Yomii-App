import { router } from 'expo-router';
import { Alert } from 'react-native';
import { THEME_CHOICES, themeLabel } from '../services/palette';
import { useTheme } from './useTheme';

// Hộp chọn Chế độ tối (Theo máy / Sáng / Tối). Đổi giao diện thì app dựng lại màn hình,
// nên mở lại màn đang đứng (returnTo) để người dùng không bị đưa về Trang chủ.
export function useThemePicker(returnTo) {
  const { choice, setChoice } = useTheme();
  const pick = () =>
    Alert.alert(
      'Chế độ tối',
      'Chọn giao diện cho Yomii. Theo máy: đổi theo cài đặt sáng/tối của điện thoại.',
      THEME_CHOICES.map(([value, label]) => ({
        text: (value === choice ? '✓ ' : '') + label,
        onPress: () => {
          if (setChoice(value) && returnTo) setTimeout(() => router.navigate(returnTo), 80);
        },
      })),
      { cancelable: true },
    );
  return { label: themeLabel(choice), pick };
}
