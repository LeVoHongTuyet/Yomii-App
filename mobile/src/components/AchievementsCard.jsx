import { Ionicons } from '@expo/vector-icons';
import { useCallback, useState } from 'react';
import { Alert, Pressable, View } from 'react-native';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { badgeIcon } from '../services/badges';
import Text from './ThemedText';

// GM19: thành tích đọc trên server (mọi máy): số chương, chuỗi ngày, huy hiệu
// GM27: chạm huy hiệu đã đạt để hiện nó cạnh tên khi bình luận; chạm lại để app tự chọn
export default function AchievementsCard({ enabled }) {
  const { authed } = useAuth();
  const load = useCallback(() => authed(api.getAchievements), [authed]);
  const { data: loaded, error, reload } = useLoad(load, { enabled });
  const [changed, setChanged] = useState(null);
  const [busy, setBusy] = useState(false);
  const data = changed || loaded;

  async function feature(badge) {
    if (!badge.earned || busy) return;
    setBusy(true);
    try {
      setChanged(await authed(api.setFeaturedBadge, data.featured === badge.key ? '' : badge.key));
    } catch (e) {
      Alert.alert('Chưa đổi được huy hiệu', e.message);
    } finally {
      setBusy(false);
    }
  }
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
      {data.shown ? (
        <Text style={{ color: tc('#6b6472'), fontSize: 13 }}>
          Hiện cạnh tên khi bình luận: <Text style={{ fontWeight: '800', color: tc('#7a4700') }}>{data.badges.find((b) => b.key === data.shown)?.title}</Text>
          {data.featured ? '' : ' (tự chọn)'}. Chạm huy hiệu đã đạt để đổi.
        </Text>
      ) : null}
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
        {data.badges.map((b) => {
          const shown = b.key === data.shown;
          return (
            <Pressable key={b.key} disabled={!b.earned || busy} onPress={() => feature(b)}
              accessibilityRole={b.earned ? 'button' : undefined} accessibilityState={{ selected: shown, disabled: !b.earned }}
              accessibilityLabel={`${b.title}: ${b.description}. ${b.earned ? (shown ? 'Đang hiện cạnh tên' : 'Đã đạt, chạm để hiện cạnh tên') : `Tiến độ ${b.progress} trên ${b.target}`}`}
              style={{ width: '23%', flexGrow: 1, alignItems: 'center', padding: 8, gap: 4, borderRadius: 14,
                borderWidth: 2, borderColor: shown ? tc('#d88a16') : 'transparent',
                backgroundColor: tc(b.earned ? '#fff1d6' : '#f6f1f8'), opacity: b.earned ? 1 : 0.75 }}>
              <Ionicons name={badgeIcon(b.key)} size={24} color={tc(b.earned ? '#d88a16' : '#b9a7c4')} />
              <Text numberOfLines={2} style={{ fontSize: 11, fontWeight: '800', textAlign: 'center', color: tc(b.earned ? '#7a4700' : '#85627c') }}>{b.title}</Text>
              {!b.earned && <Text style={{ fontSize: 10, color: tc('#85627c') }}>{b.progress}/{b.target}</Text>}
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}
