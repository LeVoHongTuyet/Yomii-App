import { Ionicons, MaterialCommunityIcons } from '@expo/vector-icons';
import { router } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Alert, Image, KeyboardAvoidingView, Modal, Platform, Pressable, ScrollView, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import { donateError, formatCoins } from '../services/wallet';
import Text from './ThemedText';

const ink = '#3f0b52';
const rose = '#d6336c';
const medal = ['#d99a00', '#8c99a6', '#b06a3b'];

function Avatar({ person, size = 36 }) {
  if (person.avatar) return <Image source={{ uri: person.avatar }} style={{ width: size, height: size, borderRadius: size / 2 }} />;
  return (
    <View style={{ width: size, height: size, borderRadius: size / 2, alignItems: 'center', justifyContent: 'center', backgroundColor: tc('#f4e1ec') }}>
      <Text style={{ color: tc(rose), fontWeight: '900' }}>{(person.name || '?').slice(0, 1).toUpperCase()}</Text>
    </View>
  );
}

// GM24: tặng xu ủng hộ truyện và bảng "Top người ủng hộ"
export default function SupportCard({ storyId, title }) {
  const { user, optional, authed } = useAuth();
  const { bottom } = useSafeAreaInsets();
  const load = useCallback(() => optional(api.getSupporters, storyId), [optional, storyId]);
  const { data, reload } = useLoad(load);
  const [open, setOpen] = useState(false);
  const [amount, setAmount] = useState('100');
  const [message, setMessage] = useState('');
  const [balance, setBalance] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function show() {
    setOpen(true);
    setError('');
    if (user) authed(api.getWallet).then((w) => setBalance(w.coins)).catch(() => setBalance(null));
  }

  function close() {
    if (busy) return;
    setOpen(false);
  }

  async function send() {
    if (!user) {
      setOpen(false);
      router.push('/login');
      return;
    }
    const problem = donateError(amount, balance);
    if (problem) return setError(problem);
    setBusy(true);
    setError('');
    try {
      const done = await authed(api.donate, storyId, Number(amount), message.trim() || null);
      setBalance(done.balance);
      setMessage('');
      reload();
      setBusy(false);
      setOpen(false);
      Alert.alert('Cảm ơn bạn!', `Đã ủng hộ ${formatCoins(done.coins)} xu cho “${title}”. Ví còn ${formatCoins(done.balance)} xu.`);
    } catch (e) {
      setBusy(false);
      if (e.status === 402) {
        Alert.alert('Chưa đủ xu', e.message, [
          { text: 'Để sau', style: 'cancel' },
          { text: 'Nạp xu', onPress: () => { setOpen(false); router.push('/wallet'); } },
        ]);
      } else setError(e.message);
    }
  }

  const top = data?.top || [];
  const amounts = data?.amounts || [50, 100, 200, 500, 1000];
  return (
    <View style={{ marginHorizontal: 16, marginTop: 14, padding: 16, borderRadius: 20, gap: 10,
      backgroundColor: tc('#fff4f8'), borderWidth: 1, borderColor: tc('#f6cfe0') }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
        <Ionicons name="heart" size={20} color={tc(rose)} />
        <Text accessibilityRole="header" style={{ flex: 1, fontSize: 17, fontWeight: '900', color: tc(ink) }}>Top người ủng hộ</Text>
        {data ? <Text style={{ color: tc('#85627c'), fontSize: 13 }}>{formatCoins(data.totalCoins)} xu · {data.supporters} người</Text> : null}
      </View>
      {top.length ? top.slice(0, 3).map((p) => (
        <View key={p.username} accessibilityLabel={`Hạng ${p.rank}: ${p.name}, ${p.coins} xu`}
          style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
          <MaterialCommunityIcons name="medal" size={22} color={medal[p.rank - 1] || tc('#b9a3b5')} />
          <Avatar person={p} size={32} />
          <Text numberOfLines={1} style={{ flex: 1, fontWeight: '700', color: tc(ink) }}>{p.name}</Text>
          <Text style={{ color: tc(rose), fontWeight: '900' }}>{formatCoins(p.coins)} xu</Text>
        </View>
      )) : <Text style={{ color: tc('#85627c') }}>Chưa có ai ủng hộ. Hãy là người đầu tiên!</Text>}
      {data?.mine ? <Text style={{ color: tc('#85627c'), fontSize: 13 }}>Bạn đã ủng hộ {formatCoins(data.mine)} xu</Text> : null}
      <Pressable accessibilityRole="button" onPress={show}
        style={{ minHeight: 46, borderRadius: 23, flexDirection: 'row', gap: 8, alignItems: 'center', justifyContent: 'center', backgroundColor: tc(rose) }}>
        <MaterialCommunityIcons name="alpha-y-circle" size={20} color="#ffd166" />
        <Text style={{ color: '#fff', fontWeight: '900' }}>{top.length > 3 ? 'Xem bảng và ủng hộ' : 'Tặng xu ủng hộ'}</Text>
      </Pressable>

      <Modal visible={open} transparent animationType="slide" onRequestClose={close}>
        <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined}
          style={{ flex: 1, justifyContent: 'flex-end', backgroundColor: '#16042066' }}>
          <Pressable accessibilityRole="button" accessibilityLabel="Đóng" style={{ flex: 1 }} onPress={close} />
          <View style={{ maxHeight: '85%', backgroundColor: tc('#fffcf8'), borderTopLeftRadius: 26, borderTopRightRadius: 26,
            padding: 20, paddingBottom: bottom + 16 }}>
            <View style={{ flexDirection: 'row', alignItems: 'center' }}>
              <Text style={{ flex: 1, fontSize: 20, fontWeight: '900', color: tc(ink) }}>Ủng hộ truyện</Text>
              <Pressable accessibilityRole="button" accessibilityLabel="Đóng" onPress={close} hitSlop={8}
                style={{ width: 44, height: 44, alignItems: 'center', justifyContent: 'center' }}>
                <Ionicons name="close" size={24} color={tc(ink)} />
              </Pressable>
            </View>
            <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={{ gap: 10 }}>
              <Text numberOfLines={2} style={{ color: tc('#85627c') }}>{title}</Text>
              {top.map((p) => (
                <View key={p.username} style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
                  <Text style={{ width: 24, textAlign: 'center', fontWeight: '900', color: medal[p.rank - 1] || tc('#85627c') }}>{p.rank}</Text>
                  <Avatar person={p} />
                  <Text numberOfLines={1} style={{ flex: 1, fontWeight: '700', color: tc(ink) }}>{p.name}</Text>
                  <Text style={{ color: tc(rose), fontWeight: '900' }}>{formatCoins(p.coins)} xu</Text>
                </View>
              ))}
              <Text style={{ marginTop: 6, fontWeight: '800', color: tc(ink) }}>Chọn số xu</Text>
              <View accessibilityRole="radiogroup" style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
                {amounts.map((n) => {
                  const on = String(n) === amount;
                  return (
                    <Pressable key={n} accessibilityRole="radio" accessibilityState={{ checked: on }} onPress={() => setAmount(String(n))}
                      style={{ minHeight: 44, paddingHorizontal: 16, borderRadius: 22, justifyContent: 'center', borderWidth: 2,
                        borderColor: on ? tc(rose) : tc('#f0d6e2'), backgroundColor: on ? tc('#ffe4ef') : tc('#fff') }}>
                      <Text style={{ fontWeight: '800', color: on ? tc(rose) : tc(ink) }}>{formatCoins(n)} xu</Text>
                    </Pressable>
                  );
                })}
              </View>
              <TextInput value={amount} onChangeText={(t) => setAmount(t.replace(/[^0-9]/g, ''))} keyboardType="number-pad"
                accessibilityLabel="Số xu khác" placeholder="Số xu khác" placeholderTextColor={tc('#a0869b')} maxLength={6}
                style={{ minHeight: 46, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), paddingHorizontal: 12, color: tc(ink), fontSize: 16 }} />
              <TextInput value={message} onChangeText={setMessage} maxLength={100}
                accessibilityLabel="Lời nhắn cho tác giả" placeholder="Lời nhắn cho tác giả (không bắt buộc)" placeholderTextColor={tc('#a0869b')}
                style={{ minHeight: 46, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), paddingHorizontal: 12, color: tc(ink), fontSize: 15 }} />
              {user && balance != null ? <Text style={{ color: tc('#85627c') }}>Ví của bạn: {formatCoins(balance)} xu</Text> : null}
              {error ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{error}</Text> : null}
              <Pressable accessibilityRole="button" accessibilityState={{ busy }} disabled={busy} onPress={send}
                style={{ minHeight: 50, borderRadius: 25, flexDirection: 'row', gap: 8, alignItems: 'center', justifyContent: 'center',
                  backgroundColor: busy ? tc('#e8a5c0') : tc(rose) }}>
                {busy ? <ActivityIndicator color="#fff" /> : null}
                <Text style={{ color: '#fff', fontWeight: '900', fontSize: 16 }}>
                  {!user ? 'Đăng nhập để ủng hộ' : `Ủng hộ ${formatCoins(Number(amount) || 0)} xu`}
                </Text>
              </Pressable>
            </ScrollView>
          </View>
        </KeyboardAvoidingView>
      </Modal>
    </View>
  );
}
