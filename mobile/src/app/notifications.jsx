import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import Animated, { FadeInDown } from 'react-native-reanimated';

import { useAuth } from '../hooks/useAuth';
import { useTheme, useThemed } from '../hooks/useTheme';
import { notificationTime } from '../services/wallet';

const deep = '#2b0f45';
const purple = '#7c1fe0';
// Icon và màu theo loại thông báo
const KINDS = {
  TOP_UP: { icon: 'wallet', color: '#c98512', bg: '#fff1cc' },
};
const DEFAULT_KIND = { icon: 'notifications', color: purple, bg: '#efe6fb' };

export default function Notifications() {
  const { user, getNotifications, markNotificationsRead } = useAuth();
  const s = useThemed(sBase);
  const tm = useTheme();
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');

  // Lấy danh sách rồi mới đánh dấu đã đọc, để lần này vẫn thấy cái nào mới
  const load = useCallback(() => {
    if (!user) return;
    getNotifications()
      .then((list) => {
        setItems(list);
        setError('');
        if (list.some((n) => !n.read)) markNotificationsRead().catch(() => {});
      })
      .catch((e) => setError(e.message));
    // getNotifications đổi theo mỗi lần vẽ lại, chỉ cần chạy khi đổi tài khoản
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user?.id]);
  useEffect(load, [load]);

  if (!user) {
    return (
      <Empty icon="notifications-outline" title="Đăng nhập để nhận thông báo">
        <Pressable accessibilityRole="button" onPress={() => router.push('/login')} style={s.button}>
          <Text style={{ color: 'white', fontWeight: '800', fontSize: 15.5 }}>Đăng nhập</Text>
        </Pressable>
      </Empty>
    );
  }
  if (error) {
    return (
      <Empty icon="cloud-offline-outline" title={error}>
        <Pressable accessibilityRole="button" onPress={load} style={s.button}>
          <Text style={{ color: 'white', fontWeight: '800', fontSize: 15.5 }}>Thử lại</Text>
        </Pressable>
      </Empty>
    );
  }
  if (!items) return <ActivityIndicator color={tm.fg(purple)} style={{ marginTop: 60 }} />;
  if (!items.length) return <Empty icon="notifications-off-outline" title="Chưa có thông báo nào" />;

  return (
    <FlatList
      data={items}
      keyExtractor={(n) => String(n.id)}
      contentContainerStyle={{ padding: 16, gap: 10 }}
      renderItem={({ item, index }) => {
        const kind = KINDS[item.kind] ?? DEFAULT_KIND;
        return (
          <Animated.View entering={FadeInDown.delay(Math.min(index, 6) * 50).duration(300)}>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`${item.read ? '' : 'Mới. '}${item.title}. ${item.body}`}
              onPress={item.kind === 'TOP_UP' ? () => router.push('/top-up') : undefined}
              style={[s.item, !item.read && s.unread]}
            >
              <View style={[s.icon, { backgroundColor: kind.bg }]}>
                <Ionicons name={kind.icon} size={22} color={kind.color} />
              </View>
              <View style={{ flex: 1 }}>
                <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
                  <Text style={[s.title, { flex: 1 }]} numberOfLines={1}>{item.title}</Text>
                  <Text style={s.time}>{notificationTime(item.createdAt)}</Text>
                </View>
                <Text style={s.body}>{item.body}</Text>
              </View>
              {!item.read ? <View style={g.dot} /> : null}
            </Pressable>
          </Animated.View>
        );
      }}
    />
  );
}

function Empty({ icon, title, children }) {
  const s = useThemed(sBase);
  const tm = useTheme();
  return (
    <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', padding: 32, gap: 14 }}>
      <View style={[s.icon, { width: 72, height: 72, borderRadius: 36, backgroundColor: tm.bg('#efe6fb') }]}>
        <Ionicons name={icon} size={34} color={tm.fg(purple)} />
      </View>
      <Text style={[s.title, { textAlign: 'center' }]}>{title}</Text>
      {children}
    </View>
  );
}

const g = StyleSheet.create({
  dot: { position: 'absolute', top: 14, right: 12, width: 9, height: 9, borderRadius: 5, backgroundColor: '#ff3b30' },
});

const sBase = StyleSheet.create({
  item: {
    flexDirection: 'row',
    gap: 12,
    backgroundColor: '#ffffff',
    borderRadius: 18,
    padding: 14,
    paddingRight: 26,
    boxShadow: '0 3px 12px rgba(60,20,90,0.06)',
  },
  unread: { backgroundColor: '#f7f0ff' },
  icon: { width: 44, height: 44, borderRadius: 14, alignItems: 'center', justifyContent: 'center' },
  title: { fontSize: 15.5, fontWeight: '800', color: deep },
  time: { fontSize: 12, color: '#9a8fa5' },
  body: { fontSize: 14, color: '#5d5168', marginTop: 3, lineHeight: 20 },
  button: { backgroundColor: purple, height: 50, borderRadius: 25, paddingHorizontal: 32, alignItems: 'center', justifyContent: 'center' },
});
