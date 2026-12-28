import { Ionicons } from '@expo/vector-icons';
import * as Linking from 'expo-linking';
import { router } from 'expo-router';
import * as WebBrowser from 'expo-web-browser';
import { useState } from 'react';
import { ActivityIndicator, Pressable, View } from 'react-native';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';
import { formatVnd, parseReturn, vipLeft } from '../services/wallet';
import Text from './ThemedText';

// GM23: gói tháng VIP. Trả qua VNPay một lần, trong N ngày đọc mọi chương đọc sớm không tốn xu.
// wallet: dữ liệu /wallet (vip, vipUntil); offer: /wallet/vip (price, days, canBuy)
export default function VipCard({ wallet, offer }) {
  const { authed } = useAuth();
  const [paying, setPaying] = useState(false);
  const [error, setError] = useState('');
  if (!offer) return null;
  const left = wallet?.vip ? vipLeft(wallet.vipUntil) : '';

  async function buy() {
    if (paying) return;
    setPaying(true);
    setError('');
    try {
      const back = Linking.createURL('wallet/result');
      const { txnRef, payUrl } = await authed(api.startVip, back);
      const result = await WebBrowser.openAuthSessionAsync(payUrl, back);
      const returned = result.type === 'success' ? parseReturn(result.url) : null;
      router.push({ pathname: '/wallet/result', params: { txnRef: returned?.txnRef || txnRef } });
    } catch (e) {
      setError(e.message);
    } finally {
      setPaying(false);
    }
  }

  const disabled = paying || !offer.canBuy;
  return (
    <View style={{ borderRadius: 20, padding: 16, gap: 10, backgroundColor: tc('#fff7e0'), borderWidth: 1, borderColor: tc('#f2d27a') }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
        <Ionicons name="diamond" size={22} color={tc('#b7791f')} />
        <Text accessibilityRole="header" style={{ flex: 1, fontSize: 18, fontWeight: '900', color: tc('#5c3b00') }}>Gói tháng VIP</Text>
        {left ? (
          <View style={{ paddingHorizontal: 10, paddingVertical: 3, borderRadius: 10, backgroundColor: tc('#b7791f') }}>
            <Text style={{ color: '#fff', fontSize: 12, fontWeight: '900' }}>Đang dùng</Text>
          </View>
        ) : null}
      </View>
      <Text style={{ color: tc('#6b4a00') }}>
        Trả {formatVnd(offer.price)} một lần, đọc mọi chương đọc sớm trong {offer.days} ngày mà không tốn xu.
      </Text>
      {left ? <Text style={{ color: tc('#5c3b00'), fontWeight: '800' }}>{left}</Text> : null}
      <Pressable accessibilityRole="button" accessibilityState={{ disabled, busy: paying }} disabled={disabled} onPress={buy}
        style={{ minHeight: 48, borderRadius: 24, flexDirection: 'row', gap: 8, alignItems: 'center', justifyContent: 'center',
          backgroundColor: disabled ? tc('#d9c38c') : tc('#b7791f') }}>
        {paying ? <ActivityIndicator color="#fff" /> : null}
        <Text style={{ color: '#fff', fontWeight: '900' }}>
          {paying ? 'Đang mở VNPay…' : left ? `Gia hạn thêm ${offer.days} ngày · ${formatVnd(offer.price)}` : `Mua gói · ${formatVnd(offer.price)}`}
        </Text>
      </Pressable>
      {!offer.canBuy ? <Text style={{ color: tc('#9f2340') }}>Cổng thanh toán đang bảo trì, vui lòng quay lại sau.</Text> : null}
      {error ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{error}</Text> : null}
    </View>
  );
}
