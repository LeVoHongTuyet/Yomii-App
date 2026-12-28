import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useEffect, useState } from 'react';
import { ActivityIndicator, Pressable, View } from 'react-native';
import Text from '../../components/ThemedText';
import { useAuth } from '../../hooks/useAuth';
import { c as tc } from '../../hooks/useTheme';
import { formatCoins, formatVnd } from '../../services/wallet';

const POLL_MS = 2000;
const POLL_TIMES = 15;

// Màn kết quả nạp xu (TT2): hỏi server tới khi VNPay xác nhận (thành công hoặc thất bại)
export default function TopupResult() {
  const { txnRef } = useLocalSearchParams();
  const { user, getTopup } = useAuth();
  const [txn, setTxn] = useState(null);
  const [error, setError] = useState('');
  const [tries, setTries] = useState(0);

  useEffect(() => {
    if (!user || !txnRef) return;
    let alive = true;
    let timer;
    const check = async (n) => {
      try {
        const found = await getTopup(String(txnRef));
        if (!alive) return;
        setTxn(found);
        setError('');
        if (found.status === 'PENDING' && n < POLL_TIMES) timer = setTimeout(() => check(n + 1), POLL_MS);
      } catch (e) {
        if (!alive) return;
        setError(e.message);
        if (n < POLL_TIMES) timer = setTimeout(() => check(n + 1), POLL_MS);
      }
      setTries(n);
    };
    check(0);
    return () => { alive = false; clearTimeout(timer); };
  }, [user, txnRef, getTopup]);

  const status = txn?.status;
  const waiting = !txn || (status === 'PENDING' && tries < POLL_TIMES);
  const ok = status === 'SUCCESS';
  const icon = ok ? 'checkmark-circle' : waiting ? null : status === 'PENDING' ? 'time-outline' : 'close-circle';
  const vip = txn?.type === 'VIP';
  const title = ok ? (vip ? 'Mua gói tháng thành công' : 'Nạp xu thành công') : waiting ? 'Đang chờ VNPay xác nhận…'
    : status === 'PENDING' ? 'Chưa có kết quả thanh toán' : 'Thanh toán chưa thành công';

  return (
    <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', padding: 28, gap: 12, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: vip ? 'Kết quả mua gói tháng' : 'Kết quả nạp xu' }} />
      {icon ? <Ionicons name={icon} size={72} color={ok ? tc('#1d9a5b') : status === 'PENDING' ? tc('#b54708') : tc('#c0293b')} />
        : <ActivityIndicator size="large" color={tc('#8200d9')} />}
      <Text accessibilityRole="header" accessibilityLiveRegion="polite"
        style={{ fontSize: 24, fontWeight: '900', textAlign: 'center', color: tc('#3f0b52') }}>{title}</Text>
      {ok && !vip ? <Text style={{ fontSize: 18, color: tc('#1d7a4d'), fontWeight: '800' }}>+{formatCoins(txn.coins)} xu · Số dư {formatCoins(txn.balanceAfter)} xu</Text> : null}
      {ok && vip ? <Text style={{ fontSize: 17, color: tc('#1d7a4d'), fontWeight: '800', textAlign: 'center' }}>Đọc mọi chương đọc sớm miễn phí trong thời gian gói tháng.</Text> : null}
      {txn?.amount ? <Text style={{ color: tc('#524959') }}>{txn.title} · {formatVnd(txn.amount)}</Text> : null}
      {!ok && !waiting && status !== 'PENDING' ? <Text style={{ color: tc('#524959'), textAlign: 'center' }}>Bạn đã hủy hoặc thanh toán bị từ chối. Ví không bị trừ tiền.</Text> : null}
      {!ok && !waiting && status === 'PENDING' ? <Text style={{ color: tc('#524959'), textAlign: 'center' }}>Nếu bạn đã trả tiền, {vip ? 'gói tháng sẽ kích hoạt' : 'xu sẽ được cộng'} khi VNPay xác nhận. Xem lại trong Lịch sử giao dịch.</Text> : null}
      {error && !txn ? <Text style={{ color: tc('#9f2340'), textAlign: 'center' }}>{error}</Text> : null}
      {txnRef ? <Text style={{ color: tc('#a0869b'), fontSize: 12 }}>Mã giao dịch: {txnRef}</Text> : null}
      <View style={{ flexDirection: 'row', gap: 10, marginTop: 10 }}>
        <Pressable accessibilityRole="button" onPress={() => router.replace('/wallet/history')}
          style={{ minHeight: 48, paddingHorizontal: 18, borderRadius: 24, justifyContent: 'center', borderWidth: 2, borderColor: tc('#8200d9') }}>
          <Text style={{ color: tc('#8200d9'), fontWeight: '800' }}>Lịch sử giao dịch</Text>
        </Pressable>
        <Pressable accessibilityRole="button" onPress={() => (router.canGoBack() ? router.back() : router.replace('/wallet'))}
          style={{ minHeight: 48, paddingHorizontal: 22, borderRadius: 24, justifyContent: 'center', backgroundColor: tc('#8200d9') }}>
          <Text style={{ color: '#fff', fontWeight: '800' }}>Xong</Text>
        </Pressable>
      </View>
    </View>
  );
}
