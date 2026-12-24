import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import { useCallback, useState } from 'react';
import { FlatList, Pressable, ScrollView, View } from 'react-native';
import Chip from '../components/Chip';
import { Cover } from '../components/ReadingRow';
import Status from '../components/Status';
import Text from '../components/ThemedText';
import { getRankings } from '../data/api';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { RANK_METRICS, RANK_PERIODS, rankValue } from '../services/community';

const medals = ['#f0b323', '#a9b4c2', '#cd7f45'];

// GM3: bảng xếp hạng truyện xem nhiều, yêu thích nhiều, đánh giá cao theo ngày, tuần, tháng
export default function Rankings() {
  const [metric, setMetric] = useState('views');
  const [period, setPeriod] = useState('week');
  const load = useCallback(() => getRankings(metric, period), [metric, period]);
  const { data, error, loading, reload } = useLoad(load);

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Bảng xếp hạng' }} />
      <View style={{ flexDirection: 'row', paddingHorizontal: 12, paddingTop: 10, gap: 8 }}>
        {RANK_METRICS.map(m => {
          const active = metric === m.key;
          return (
            <Pressable key={m.key} accessibilityRole="tab" accessibilityState={{ selected: active }}
              onPress={() => setMetric(m.key)}
              style={{ flex: 1, minHeight: 64, borderRadius: 16, alignItems: 'center', justifyContent: 'center', gap: 4,
                backgroundColor: active ? tc('#8200d9') : tc('#f3e7f8') }}>
              <Ionicons name={active ? m.icon.replace('-outline', '') : m.icon} size={22} color={active ? '#fff' : tc('#7019bc')} />
              <Text style={{ fontWeight: '800', color: active ? '#fff' : tc('#480c40') }}>{m.label}</Text>
            </Pressable>
          );
        })}
      </View>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} style={{ flexGrow: 0 }}
        contentContainerStyle={{ paddingHorizontal: 12, gap: 6 }}>
        {RANK_PERIODS.map(p => (
          <Chip key={p.key} label={p.label} active={period === p.key} onPress={() => setPeriod(p.key)} />
        ))}
      </ScrollView>
      {loading || (error && !data) ? <Status error={error} onRetry={reload} /> : (
        <FlatList
          data={data}
          keyExtractor={item => String(item.story.id)}
          contentContainerStyle={{ padding: 12, gap: 10 }}
          onRefresh={reload}
          refreshing={false}
          renderItem={({ item }) => (
            <Pressable accessibilityRole="button" onPress={() => router.push('/story/' + item.story.id)}
              accessibilityLabel={`Hạng ${item.rank}: ${item.story.title}, ${rankValue(metric, item)}`}
              style={{ flexDirection: 'row', alignItems: 'center', gap: 12, padding: 10, borderRadius: 16, backgroundColor: tc('#ffffff') }}>
              <View style={{ width: 34, alignItems: 'center' }}>
                {item.rank <= 3 ? <Ionicons name="trophy" size={26} color={medals[item.rank - 1]} />
                  : <Text style={{ fontSize: 18, fontWeight: '900', color: tc('#a0869b') }}>{item.rank}</Text>}
              </View>
              <Cover story={item.story} style={{ width: 54, height: 78, borderRadius: 10 }} />
              <View style={{ flex: 1, gap: 4 }}>
                <Text numberOfLines={2} style={{ fontSize: 16, fontWeight: '800', color: tc('#480c40') }}>{item.story.title}</Text>
                {!!item.story.authorName && <Text numberOfLines={1} style={{ color: tc('#85627c') }}>{item.story.authorName}</Text>}
                <Text style={{ color: tc('#7019bc'), fontWeight: '700' }}>{rankValue(metric, item)}</Text>
              </View>
            </Pressable>
          )}
          ListEmptyComponent={
            <Text style={{ textAlign: 'center', marginTop: 40, color: tc('#85627c'), paddingHorizontal: 30 }}>
              Chưa có dữ liệu xếp hạng trong khoảng thời gian này.
            </Text>
          }
        />
      )}
    </View>
  );
}
