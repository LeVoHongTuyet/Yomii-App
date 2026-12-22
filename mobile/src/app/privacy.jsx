import { Stack } from 'expo-router';
import { ScrollView, View } from 'react-native';
import Text from '../components/ThemedText';
import { c as tc, themed } from '../hooks/useTheme';
import { PRIVACY_SECTIONS, PRIVACY_UPDATED } from '../services/supportContent';

const s = themed(() => ({
  card: { backgroundColor: tc('#ffffff'), borderRadius: 16, padding: 16, gap: 10 },
  title: { fontSize: 17, fontWeight: '800', color: tc('#241630') },
  body: { flex: 1, fontSize: 15, lineHeight: 22, color: tc('#524959') },
}));

// Chính sách bảo mật (F12): Yomii lưu gì, dùng làm gì, ai nhận, bạn làm được gì
export default function Privacy() {
  return (
    <>
      <Stack.Screen options={{ title: 'Chính sách bảo mật' }} />
      <ScrollView contentContainerStyle={{ padding: 16, paddingBottom: 40, gap: 12 }}>
        <Text style={{ fontSize: 15, lineHeight: 22, color: tc('#524959') }}>
          Trang này cho biết Yomii lưu những dữ liệu nào của bạn, dùng để làm gì và bạn có thể thay đổi ra sao.
        </Text>
        <Text style={{ fontSize: 13, color: tc('#7b7283') }}>Cập nhật: {PRIVACY_UPDATED}</Text>
        {PRIVACY_SECTIONS.map((section) => (
          <View key={section.title} style={s.card}>
            <Text style={s.title}>{section.title}</Text>
            {section.items.map((item) => (
              <View key={item} style={{ flexDirection: 'row', gap: 10 }}>
                <Text style={{ fontSize: 15, lineHeight: 22, color: tc('#7c16e0') }}>•</Text>
                <Text style={s.body}>{item}</Text>
              </View>
            ))}
          </View>
        ))}
      </ScrollView>
    </>
  );
}
