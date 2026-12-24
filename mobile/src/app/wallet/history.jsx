import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import { useCallback, useState } from 'react';
import { FlatList, Pressable, ScrollView, View } from 'react-native';
import Status from '../../components/Status';
import Text from '../../components/ThemedText';
import { useAuth } from '../../hooks/useAuth';
import { useLoad } from '../../hooks/useLoad';
import { c as tc } from '../../hooks/useTheme';
import { timeAgo } from '../../services/timeAgo';
import { formatVnd, signedCoins, TXN_STATUS, TXN_TYPES, txnIcon } from '../../services/wallet';

// TT4 Lịch sử giao dịch: nạp, mở khóa, điều chỉnh; lọc theo loại
export default function History() {
  const { getTransactions } = useAuth();
  const [type, setType] = useState('');
  const load = useCallback(() => getTransactions(type), [getTransactions, type]);
  const { data, error, loading, reload } = useLoad(load);

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Lịch sử giao dịch' }} />
      <View>
        <ScrollView horizontal showsHorizontalScrollIndicator={false} accessibilityRole="tablist"
          contentContainerStyle={{ padding: 12, gap: 8 }}>
          {TXN_TYPES.map((t) => {
            const on = t.key === type;
            return (
              <Pressable key={t.key || 'all'} accessibilityRole="tab" accessibilityState={{ selected: on }}
                onPress={() => setType(t.key)}
                style={{ minHeight: 40, paddingHorizontal: 16, borderRadius: 20, justifyContent: 'center',
                  backgroundColor: on ? tc('#8200d9') : tc('#f1e5fb') }}>
                <Text style={{ color: on ? '#fff' : tc('#4b1a6b'), fontWeight: '700' }}>{t.label}</Text>
              </Pressable>
            );
          })}
        </ScrollView>
      </View>
      {loading && !data || error && !data ? <Status error={error} onRetry={reload} /> : (
        <FlatList
          data={data}
          keyExtractor={(item) => String(item.id)}
          onRefresh={reload}
          refreshing={false}
          contentContainerStyle={{ paddingHorizontal: 12, paddingBottom: 30, gap: 8 }}
          renderItem={({ item }) => {
            const status = TXN_STATUS[item.status] || TXN_STATUS.PENDING;
            const plus = item.coins > 0;
            return (
              <Pressable accessibilityRole={item.storyId ? 'button' : undefined} disabled={!item.storyId}
                onPress={() => router.push('/chapter/' + item.chapterId)}
                accessibilityLabel={`${item.title}, ${signedCoins(item.coins)} xu, ${status.label}`}
                style={{ flexDirection: 'row', gap: 12, padding: 14, borderRadius: 16, backgroundColor: tc('#ffffff'), alignItems: 'center' }}>
                <View style={{ width: 42, height: 42, borderRadius: 21, alignItems: 'center', justifyContent: 'center', backgroundColor: tc('#f1e5fb') }}>
                  <Ionicons name={txnIcon(item.type)} size={22} color={tc('#7019bc')} />
                </View>
                <View style={{ flex: 1, gap: 2 }}>
                  <Text numberOfLines={2} style={{ fontWeight: '800', color: tc('#3f0b52') }}>{item.title}</Text>
                  {item.note ? <Text style={{ color: tc('#524959') }}>{item.note}</Text> : null}
                  <Text style={{ color: tc('#a0869b'), fontSize: 12 }}>
                    {[timeAgo(item.createdAt), item.amount ? formatVnd(item.amount) : '', item.txnRef || ''].filter(Boolean).join(' · ')}
                  </Text>
                </View>
                <View style={{ alignItems: 'flex-end', gap: 2 }}>
                  <Text style={{ fontWeight: '900', fontSize: 16,
                    color: item.status !== 'SUCCESS' ? tc('#a0869b') : plus ? tc('#1d7a4d') : tc('#b42318') }}>{signedCoins(item.coins)}</Text>
                  <Text style={{ fontSize: 12, fontWeight: '700', color: tc(status.color) }}>{status.label}</Text>
                </View>
              </Pressable>
            );
          }}
          ListEmptyComponent={
            <View style={{ alignItems: 'center', marginTop: 60, gap: 10 }}>
              <Ionicons name="receipt-outline" size={44} color={tc('#c9a9d0')} />
              <Text style={{ color: tc('#85627c') }}>Chưa có giao dịch nào.</Text>
            </View>
          }
        />
      )}
    </View>
  );
}
