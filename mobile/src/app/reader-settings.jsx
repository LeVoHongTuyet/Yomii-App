import { Stack } from 'expo-router';
import { Platform, ScrollView, Text, View, useColorScheme } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import ReaderSettings, { PAPERS } from '../components/reader/ReaderSettings';
import Status from '../components/Status';
import { useAuth } from '../hooks/useAuth';
import { useReaderPrefs } from '../hooks/useReaderPrefs';
import { lineHeight, resolveTheme } from '../services/readerPrefs';

const colors = { ink: '#480939', accent: '#7c16e0', tint: '#eedbff', line: '#e3d4dc' };
const inks = { light: '#30152f', sepia: '#3b2814', dark: '#f9eafa' };
const sample = 'Gió heo may thổi qua hàng cây, lá vàng rơi đầy lối nhỏ. Nàng dừng lại bên hiên, '
  + 'khẽ mở cuốn sách cũ và đọc tiếp trang còn dang dở.';

// Cùng một chỗ lưu với nút Aa trong trình đọc: đổi ở đây thì lần đọc sau áp dụng luôn.
export default function ReaderSettingsScreen() {
  const { user, ready } = useAuth();
  const userId = user?.id ?? user?.username ?? 'guest';
  const [prefs, update] = useReaderPrefs(userId);
  const scheme = useColorScheme();
  const { bottom } = useSafeAreaInsets();
  if (!ready || !prefs) return <Status />;
  const theme = resolveTheme(prefs.theme, scheme);

  return (
    <ScrollView contentContainerStyle={{ padding: 18, paddingBottom: bottom + 24, gap: 22 }}>
      <Stack.Screen options={{ title: 'Cài đặt đọc truyện' }} />
      <View accessible accessibilityLabel="Xem trước chữ khi đọc"
        style={{ backgroundColor: PAPERS[theme], borderRadius: 18, padding: 18, borderWidth: 1, borderColor: colors.line }}>
        <Text style={{ fontSize: 13, fontWeight: '800', color: '#8200d9', marginBottom: 6 }}>XEM TRƯỚC</Text>
        <Text style={{ fontFamily: Platform.OS === 'ios' ? 'Georgia' : 'serif', fontSize: prefs.size, lineHeight: lineHeight(prefs.size, prefs.spacing),
          color: inks[theme] }}>{sample}</Text>
      </View>
      <ReaderSettings prefs={prefs} onChange={update} colors={colors}
        sections={['size', 'spacing', 'theme', 'comic']} />
      <Text style={{ color: '#7b7283', lineHeight: 20 }}>
        Cỡ chữ, giãn dòng và màu nền dùng cho truyện chữ. Có thể đổi nhanh bằng nút Aa khi đang đọc.
        Truyện tranh đổi được ngay trên thanh tiêu đề khi đọc.
      </Text>
    </ScrollView>
  );
}
