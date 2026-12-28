import { Ionicons, MaterialCommunityIcons } from '@expo/vector-icons';
import * as Linking from 'expo-linking';
import { router, Stack, useFocusEffect } from 'expo-router';
import * as WebBrowser from 'expo-web-browser';
import { useCallback, useState } from 'react';
import { Pressable, ScrollView, View } from 'react-native';
import CheckInCard from '../../components/CheckInCard';
import GiftCodeCard from '../../components/GiftCodeCard';
import MissionsCard from '../../components/MissionsCard';
import Status from '../../components/Status';
import Text from '../../components/ThemedText';
import VipCard from '../../components/VipCard';
import * as api from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import { useLoad } from '../../hooks/useLoad';
import { c as tc } from '../../hooks/useTheme';
import { formatCoins, formatVnd, parseReturn } from '../../services/wallet';

const purple = '#8200d9';

function promoEnd(value) {
  const d = new Date(value);
  const pad = (n) => String(n).padStart(2, '0');
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
}
const deep = '#3f0b52';

// TT1 Ví xu + TT2 Nạp xu: số dư, chọn gói, trả qua VNPay, xem lịch sử giao dịch
export default function Wallet() {
  const { user, getWallet, startTopup, authed } = useAuth();
  const { data, error, loading, reload } = useLoad(getWallet);
  const loadVip = useCallback(() => (user ? authed(api.getVip).catch(() => null) : Promise.resolve(null)), [user, authed]);
  const { data: vipOffer, reload: reloadVip } = useLoad(loadVip);
  const [picked, setPicked] = useState(null);
  const [paying, setPaying] = useState(false);
  const [payError, setPayError] = useState('');
  useFocusEffect(useCallback(() => { if (user) { reload(); reloadVip(); } }, [user, reload, reloadVip]));

  if (!user) {
    return (
      <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', padding: 30, gap: 14, backgroundColor: tc('#fffcf8') }}>
        <Stack.Screen options={{ title: 'Ví xu' }} />
        <Ionicons name="wallet-outline" size={48} color={tc('#b577bf')} />
        <Text style={{ textAlign: 'center', color: tc('#524959') }}>Đăng nhập để nạp xu và mở khóa chương đọc sớm.</Text>
        <Pressable accessibilityRole="button" onPress={() => router.push('/login')}
          style={{ minHeight: 48, paddingHorizontal: 24, borderRadius: 24, justifyContent: 'center', backgroundColor: tc(purple) }}>
          <Text style={{ color: '#fff', fontWeight: '800' }}>Đăng nhập</Text>
        </Pressable>
      </View>
    );
  }
  if (!data) return (<><Stack.Screen options={{ title: 'Ví xu' }} /><Status error={error} onRetry={reload} /></>);

  const pack = data.packs.find((p) => p.id === picked) || null;

  async function pay() {
    if (!pack || paying) return;
    setPaying(true);
    setPayError('');
    try {
      const back = Linking.createURL('wallet/result');
      const { txnRef, payUrl } = await startTopup(pack.id, back);
      // Mở trang VNPay; trả tiền xong VNPay đưa về địa chỉ app, trình duyệt tự đóng
      const result = await WebBrowser.openAuthSessionAsync(payUrl, back);
      const returned = result.type === 'success' ? parseReturn(result.url) : null;
      router.push({ pathname: '/wallet/result', params: { txnRef: returned?.txnRef || txnRef } });
    } catch (e) {
      setPayError(e.message);
    } finally {
      setPaying(false);
    }
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Ví xu' }} />
      <ScrollView contentContainerStyle={{ padding: 16, gap: 16, paddingBottom: 120 }}>
        <View style={{ borderRadius: 22, padding: 20, backgroundColor: tc('#3f0b52'), gap: 6 }}>
          <Text style={{ color: '#e9d5ff', fontWeight: '700' }}>Số dư</Text>
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
            <MaterialCommunityIcons name="alpha-y-circle" size={32} color="#ffd166" />
            <Text accessibilityLabel={`Số dư ${data.coins} xu`} style={{ color: '#fff', fontSize: 36, fontWeight: '900' }}>{formatCoins(data.coins)}</Text>
            <Text style={{ color: '#e9d5ff', fontSize: 18, fontWeight: '700' }}>xu</Text>
          </View>
          <Text style={{ color: '#d8c3ea' }}>Dùng xu để đọc sớm chương mới trước ngày mở miễn phí.</Text>
          <Pressable accessibilityRole="button" onPress={() => router.push('/wallet/history')}
            style={{ alignSelf: 'flex-start', flexDirection: 'row', alignItems: 'center', gap: 6, minHeight: 44, marginTop: 4 }}>
            <Ionicons name="receipt-outline" size={18} color="#fff" />
            <Text style={{ color: '#fff', fontWeight: '800' }}>Lịch sử giao dịch ›</Text>
          </Pressable>
        </View>

        <VipCard wallet={data} offer={vipOffer} />
        <CheckInCard onClaimed={reload} />
        <MissionsCard onClaimed={reload} />
        <GiftCodeCard onRedeemed={reload} />

        <Text accessibilityRole="header" style={{ fontSize: 20, fontWeight: '900', color: tc(deep) }}>Chọn gói nạp</Text>
        {loading && !data.packs.length ? <Status /> : null}
        <View accessibilityRole="radiogroup" style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 10 }}>
          {data.packs.map((p) => {
            const on = p.id === picked;
            return (
              <Pressable key={p.id} accessibilityRole="radio" accessibilityState={{ checked: on }}
                accessibilityLabel={`${formatCoins(p.coins)} xu, giá ${formatVnd(p.price)}${p.bonusPercent ? `, khuyến mãi thêm ${p.bonusPercent}%` : ''}`}
                onPress={() => setPicked(p.id)}
                style={{ width: '48%', flexGrow: 1, padding: 14, borderRadius: 16, gap: 4, borderWidth: 2,
                  borderColor: on ? tc(purple) : tc('#eadcf2'), backgroundColor: on ? tc('#f4e8ff') : tc('#ffffff') }}>
                <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
                  <MaterialCommunityIcons name="alpha-y-circle" size={22} color={tc('#d99a00')} />
                  <Text style={{ fontSize: 20, fontWeight: '900', color: tc(deep) }}>{formatCoins(p.coins)}</Text>
                  <Text style={{ color: tc('#6b6472') }}>xu</Text>
                </View>
                <Text style={{ color: tc(purple), fontWeight: '800' }}>{formatVnd(p.price)}</Text>
                <Text style={{ color: tc('#85627c'), fontSize: 12 }}>{p.name}</Text>
                {p.bonusPercent ? (
                  <View style={{ position: 'absolute', top: -8, right: 8, paddingHorizontal: 8, paddingVertical: 2, borderRadius: 10,
                    backgroundColor: tc('#e11d48') }}>
                    <Text style={{ color: '#fff', fontSize: 11, fontWeight: '900' }}>+{p.bonusPercent}% xu</Text>
                  </View>
                ) : null}
                {p.bonusPercent ? (
                  <Text style={{ color: tc('#be123c'), fontSize: 11 }}>
                    Gốc {formatCoins(p.baseCoins)} xu{p.bonusUntil ? ` · đến ${promoEnd(p.bonusUntil)}` : ''}
                  </Text>
                ) : null}
              </Pressable>
            );
          })}
        </View>
        {!data.packs.length ? <Text style={{ color: tc('#85627c') }}>Chưa có gói xu nào đang bán.</Text> : null}

        <Text accessibilityRole="header" style={{ fontSize: 20, fontWeight: '900', color: tc(deep) }}>Cách trả</Text>
        <View accessibilityRole="radiogroup">
          <View accessibilityRole="radio" accessibilityState={{ checked: true }}
            style={{ flexDirection: 'row', alignItems: 'center', gap: 12, padding: 14, borderRadius: 16, borderWidth: 2,
              borderColor: tc(purple), backgroundColor: tc('#ffffff') }}>
            <View style={{ width: 44, height: 30, borderRadius: 6, backgroundColor: '#005baa', alignItems: 'center', justifyContent: 'center' }}>
              <Text style={{ color: '#fff', fontWeight: '900', fontSize: 11 }}>VNPAY</Text>
            </View>
            <View style={{ flex: 1 }}>
              <Text style={{ fontWeight: '800', color: tc(deep) }}>VNPay</Text>
              <Text style={{ color: tc('#6b6472'), fontSize: 13 }}>Thẻ ATM, Internet Banking, QR, thẻ quốc tế</Text>
            </View>
            <Ionicons name="radio-button-on" size={22} color={tc(purple)} />
          </View>
        </View>
        {!data.canTopUp ? <Text style={{ color: tc('#9f2340') }}>Cổng thanh toán đang bảo trì, vui lòng quay lại sau.</Text> : null}
        {payError ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{payError}</Text> : null}
      </ScrollView>
      <View style={{ position: 'absolute', left: 0, right: 0, bottom: 0, padding: 16, paddingBottom: 28,
        backgroundColor: tc('#fffcf8'), borderTopWidth: 1, borderColor: tc('#efe4ea') }}>
        <Pressable accessibilityRole="button" accessibilityState={{ disabled: !pack || paying || !data.canTopUp, busy: paying }}
          disabled={!pack || paying || !data.canTopUp} onPress={pay}
          style={{ minHeight: 54, borderRadius: 27, alignItems: 'center', justifyContent: 'center',
            backgroundColor: !pack || paying || !data.canTopUp ? tc('#b99ec9') : tc(purple) }}>
          <Text style={{ color: '#fff', fontWeight: '900', fontSize: 17 }}>
            {paying ? 'Đang mở VNPay…' : pack ? `Nạp ${formatCoins(pack.coins)} xu · ${formatVnd(pack.price)}` : 'Chọn một gói để nạp'}
          </Text>
        </Pressable>
      </View>
    </View>
  );
}
