import { Ionicons } from '@expo/vector-icons';
import { useCallback } from 'react';
import { Pressable, View } from 'react-native';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import Text from './ThemedText';

const ICONS = {
  first: 'book', ch10: 'rocket', ch100: 'library', ch500: 'trophy',
  streak3: 'flame', streak7: 'flame', streak30: 'medal', comment10: 'chatbubbles',
};

// GM19: thành tích đọc trên server (mọi máy): số chương, chuỗi ngày, huy hiệu
export default function AchievementsCard({ enabled }) {
  const { authed } = useAuth();
  const load = useCallback(() => authed(api.getAchievements), [authed]);
  const { data, error, reload } = useLoad(load, { enabled });
  if (error && !data) {
    return (
      <Pressable accessibilityRole="button" onPress={reload} style={{ marginHorizontal: 16, minHeight: 48, justifyContent: 'center' }}>
        <Text style={{ color: tc('#9f2340') }}>Chưa tải được thành tích. Chạm để thử lại.</Text>
      </Pressable>
    );
  }
  if (!data) return null;
  const earned = data.badges.filter((b) => b.earned).length;
  const stats = [
    ['Chương đã đọc', data.totalChapters],
    ['Tuần này', data.weekChapters],
    ['Chuỗi dài nhất', data.bestStreak + ' ngày'],
  ];
  return (
    <View style={{ marginTop: 16, padding: 16, borderRadius: 22, backgroundColor: tc('#ffffff'), gap: 12,
      borderWidth: 1, borderColor: tc('#efe2f4') }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
        <Ionicons name="ribbon" size={22} color={tc('#8200d9')} />
        <Text accessibilityRole="header" style={{ flex: 1, fontSize: 18, fontWeight: '900', color: tc('#3f0b52') }}>Thành tích</Text>
        <Text style={{ color: tc('#85627c'), fontWeight: '700' }}>{earned}/{data.badges.length} huy hiệu</Text>
      </View>
      <View style={{ flexDirection: 'row' }}>
        {stats.map(([label, value], i) => (
          <View key={label} style={{ flex: 1, alignItems: 'center', borderLeftWidth: i ? 1 : 0, borderColor: tc('#efe2f4') }}>
            <Text style={{ fontSize: 20, fontWeight: '900', color: tc('#3f0b52') }}>{value}</Text>
            <Text style={{ fontSize: 12, color: tc('#85627c') }}>{label}</Text>
          </View>
        ))}
      </View>
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
        {data.badges.map((b) => (
          <View key={b.key} accessible accessibilityLabel={`${b.title}: ${b.description}. ${b.earned ? 'Đã đạt' : `Tiến độ ${b.progress} trên ${b.target}`}`}
            style={{ width: '23%', flexGrow: 1, alignItems: 'center', padding: 8, gap: 4, borderRadius: 14,
              backgroundColor: tc(b.earned ? '#fff1d6' : '#f6f1f8'), opacity: b.earned ? 1 : 0.75 }}>
            <Ionicons name={ICONS[b.key] || 'star'} size={24} color={tc(b.earned ? '#d88a16' : '#b9a7c4')} />
            <Text numberOfLines={2} style={{ fontSize: 11, fontWeight: '800', textAlign: 'center', color: tc(b.earned ? '#7a4700' : '#85627c') }}>{b.title}</Text>
            {!b.earned && <Text style={{ fontSize: 10, color: tc('#85627c') }}>{b.progress}/{b.target}</Text>}
          </View>
        ))}
      </View>
    </View>
  );
}
