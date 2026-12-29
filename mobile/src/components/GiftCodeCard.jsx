import { Ionicons } from '@expo/vector-icons';
import { useState } from 'react';
import { ActivityIndicator, Pressable, TextInput, View } from 'react-native';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';
import Text from './ThemedText';
import { offerEmailVerify } from '../services/emailVerify';

const purple = '#8200d9';

// GM14: nhập mã quà tặng nhận xu
export default function GiftCodeCard({ onRedeemed }) {
  const { authed } = useAuth();
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [failed, setFailed] = useState(false);

  async function redeem() {
    if (!code.trim() || busy) return;
    setBusy(true);
    setMessage('');
    setFailed(false);
    try {
      const result = await authed(api.redeemGiftCode, code.trim());
      setMessage(`Nhận ${result.coins} xu từ mã ${result.code}! Số dư ${result.balance} xu.`);
      setCode('');
      onRedeemed?.(result);
    } catch (e) {
      offerEmailVerify(e);
      setFailed(true);
      setMessage(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={{ borderRadius: 18, padding: 14, gap: 10, backgroundColor: tc('#ffffff'), borderWidth: 1, borderColor: tc('#eadcf2') }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Ionicons name="gift-outline" size={22} color={tc('#c2410c')} />
        <Text accessibilityRole="header" style={{ fontWeight: '900', fontSize: 16, color: tc('#3f0b52') }}>Nhập mã quà tặng</Text>
      </View>
      <View style={{ flexDirection: 'row', gap: 8 }}>
        <TextInput value={code} onChangeText={(t) => setCode(t.toUpperCase())} placeholder="Ví dụ: YOMII-TET"
          accessibilityLabel="Mã quà tặng" autoCapitalize="characters" autoCorrect={false} maxLength={30}
          returnKeyType="done" onSubmitEditing={redeem} placeholderTextColor={tc('#9b8fa6')}
          style={{ flex: 1, minHeight: 46, borderRadius: 14, borderWidth: 1, borderColor: tc('#dccbe8'), paddingHorizontal: 14,
            color: tc('#2b1d33'), backgroundColor: tc('#fbf8fd'), fontWeight: '700', letterSpacing: 1 }} />
        <Pressable accessibilityRole="button" accessibilityState={{ disabled: !code.trim() || busy, busy }}
          disabled={!code.trim() || busy} onPress={redeem}
          style={{ minHeight: 46, paddingHorizontal: 18, borderRadius: 23, alignItems: 'center', justifyContent: 'center',
            backgroundColor: !code.trim() || busy ? tc('#c9b8e6') : tc(purple) }}>
          {busy ? <ActivityIndicator color="#fff" /> : <Text style={{ color: '#fff', fontWeight: '900' }}>Nhận</Text>}
        </Pressable>
      </View>
      {message ? <Text accessibilityLiveRegion="polite" style={{ color: failed ? tc('#b42318') : tc('#1d7a4d'), fontWeight: '700' }}>{message}</Text> : null}
    </View>
  );
}
