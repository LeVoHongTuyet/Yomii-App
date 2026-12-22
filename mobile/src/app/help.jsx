import Ionicons from '@expo/vector-icons/Ionicons';
import { router, Stack } from 'expo-router';
import { useState } from 'react';
import { Pressable, ScrollView, View } from 'react-native';
import Text from '../components/ThemedText';
import { c as tc, themed } from '../hooks/useTheme';
import { HELP_FAQ, HELP_GUIDE } from '../services/supportContent';

// Trung tâm trợ giúp (F12): hướng dẫn dùng app và câu hỏi thường gặp
export default function Help() {
  const [open, setOpen] = useState(null);
  return (
    <>
      <Stack.Screen options={{ title: 'Trợ giúp' }} />
      <ScrollView contentContainerStyle={{ padding: 16, paddingBottom: 40, gap: 12 }}>
        <Text style={s.section}>Hướng dẫn nhanh</Text>
        {HELP_GUIDE.map((item) => (
          <View key={item.title} style={[s.card, { flexDirection: 'row', gap: 14 }]}>
            <View style={s.icon}>
              <Ionicons name={item.icon} size={22} color={tc('#7c16e0')} />
            </View>
            <View style={{ flex: 1, gap: 4 }}>
              <Text style={s.title}>{item.title}</Text>
              <Text style={s.body}>{item.body}</Text>
            </View>
          </View>
        ))}

        <Text style={[s.section, { marginTop: 12 }]}>Câu hỏi thường gặp</Text>
        <View style={s.card}>
          {HELP_FAQ.map((item, index) => {
            const expanded = open === index;
            return (
              <View key={item.q} style={index > 0 && { borderTopWidth: 1, borderColor: tc('#eee8f3') }}>
                <Pressable
                  accessibilityRole="button"
                  accessibilityState={{ expanded }}
                  onPress={() => setOpen(expanded ? null : index)}
                  style={{ flexDirection: 'row', alignItems: 'center', gap: 10, minHeight: 56, paddingVertical: 12 }}
                >
                  <Text style={[s.title, { flex: 1 }]}>{item.q}</Text>
                  <Ionicons name={expanded ? 'chevron-up' : 'chevron-down'} size={20} color={tc('#7b7283')} />
                </Pressable>
                {expanded ? <Text style={[s.body, { paddingBottom: 14 }]}>{item.a}</Text> : null}
              </View>
            );
          })}
        </View>

        <Pressable
          accessibilityRole="link"
          onPress={() => router.push('/privacy')}
          style={[s.card, { flexDirection: 'row', alignItems: 'center', gap: 14, marginTop: 12 }]}
        >
          <View style={s.icon}>
            <Ionicons name="shield-checkmark-outline" size={22} color={tc('#7c16e0')} />
          </View>
          <Text style={[s.title, { flex: 1 }]}>Chính sách bảo mật</Text>
          <Ionicons name="chevron-forward" size={20} color={tc('#4b4452')} />
        </Pressable>
      </ScrollView>
    </>
  );
}

const s = themed(() => ({
  section: { fontSize: 14, fontWeight: '800', color: tc('#7b7283'), textTransform: 'uppercase', marginLeft: 4 },
  card: { backgroundColor: tc('#ffffff'), borderRadius: 16, paddingHorizontal: 16, paddingVertical: 14 },
  icon: {
    width: 40,
    height: 40,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: tc('#f1e8ff'),
  },
  title: { fontSize: 16, fontWeight: '700', color: tc('#241630') },
  body: { fontSize: 15, lineHeight: 22, color: tc('#524959') },
}));
