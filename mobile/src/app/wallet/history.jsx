import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, FlatList, Modal, Pressable, ScrollView, TextInput, View } from 'react-native';
import * as api from '../../data/api';
import Status from '../../components/Status';
import Text from '../../components/ThemedText';
import { useAuth } from '../../hooks/useAuth';
import { useLoad } from '../../hooks/useLoad';
import { c as tc } from '../../hooks/useTheme';
import { timeAgo } from '../../services/timeAgo';
import { canComplain, formatVnd, signedCoins, TXN_STATUS, TXN_TYPES, txnIcon } from '../../services/wallet';

const COMPLAINT_STATUS = { OPEN: 'Đang chờ xử lý', APPROVED: 'Đã cộng xu', REJECTED: 'Bị từ chối' };

// TT4 Lịch sử giao dịch: nạp, mở khóa, điều chỉnh; lọc theo loại
export default function History() {
  const { getTransactions, authed } = useAuth();
  const [type, setType] = useState('');
  const load = useCallback(() => getTransactions(type), [getTransactions, type]);
  const { data, error, loading, reload } = useLoad(load);
  // GA16: khiếu nại đã gửi, theo mã giao dịch
  const loadComplaints = useCallback(() => authed(api.getComplaints), [authed]);
  const complaints = useLoad(loadComplaints);
  const byRef = new Map((complaints.data || []).map((c) => [c.txnRef, c]));
  const [reporting, setReporting] = useState(null);
  const [text, setText] = useState('');
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState('');

  async function send() {
    if (!text.trim() || sending) return;
    setSending(true);
    setSendError('');
    try {
      await authed(api.sendComplaint, reporting.txnRef, text.trim());
      setReporting(null);
      setText('');
      complaints.reload();
    } catch (e) {
      setSendError(e.message);
    } finally {
      setSending(false);
    }
  }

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
            const complaint = item.txnRef ? byRef.get(item.txnRef) : null;
            return (
              <View style={{ gap: 4 }}>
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
              {complaint ? (
                <Text style={{ marginHorizontal: 14, fontSize: 12, color: tc(complaint.status === 'REJECTED' ? '#b42318' : complaint.status === 'APPROVED' ? '#1d7a4d' : '#b54708') }}>
                  Khiếu nại: {COMPLAINT_STATUS[complaint.status]}{complaint.reply ? ` · ${complaint.reply}` : ''}
                </Text>
              ) : null}
              {canComplain(item) && (!complaint || complaint.status === 'REJECTED') ? (
                <Pressable accessibilityRole="button" accessibilityLabel={`Báo lỗi giao dịch ${item.txnRef}`}
                  onPress={() => { setReporting(item); setSendError(''); }}
                  style={{ alignSelf: 'flex-start', marginHorizontal: 14, minHeight: 36, flexDirection: 'row', alignItems: 'center', gap: 4 }}>
                  <Ionicons name="alert-circle-outline" size={16} color={tc('#b54708')} />
                  <Text style={{ color: tc('#b54708'), fontWeight: '800', fontSize: 13 }}>Đã trả tiền mà chưa nhận xu? Báo lỗi</Text>
                </Pressable>
              ) : null}
              </View>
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
      <Modal visible={!!reporting} transparent animationType="fade" onRequestClose={() => setReporting(null)}>
        <View style={{ flex: 1, backgroundColor: 'rgba(0,0,0,0.45)', justifyContent: 'center', padding: 20 }}>
          <View style={{ borderRadius: 20, padding: 18, gap: 12, backgroundColor: tc('#ffffff') }}>
            <Text accessibilityRole="header" style={{ fontSize: 18, fontWeight: '900', color: tc('#3f0b52') }}>Báo lỗi nạp xu</Text>
            <Text style={{ color: tc('#524959') }}>
              Giao dịch {reporting?.txnRef} · {reporting?.amount ? formatVnd(reporting.amount) : ''}. Quản trị viên sẽ đối chiếu với VNPay rồi cộng xu hoặc trả lời bạn trong hộp thư.
            </Text>
            <TextInput value={text} onChangeText={setText} multiline maxLength={500} accessibilityLabel="Mô tả vấn đề"
              placeholder="Ví dụ: tài khoản ngân hàng đã bị trừ tiền lúc 20:15 nhưng chưa nhận xu" placeholderTextColor={tc('#9b8fa6')}
              style={{ minHeight: 96, textAlignVertical: 'top', borderRadius: 14, borderWidth: 1, borderColor: tc('#dccbe8'), padding: 12,
                color: tc('#2b1d33'), backgroundColor: tc('#fbf8fd') }} />
            {sendError ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#b42318') }}>{sendError}</Text> : null}
            <View style={{ flexDirection: 'row', gap: 10, justifyContent: 'flex-end' }}>
              <Pressable accessibilityRole="button" onPress={() => setReporting(null)}
                style={{ minHeight: 44, paddingHorizontal: 18, borderRadius: 22, justifyContent: 'center', backgroundColor: tc('#f1e5fb') }}>
                <Text style={{ color: tc('#4b1a6b'), fontWeight: '800' }}>Đóng</Text>
              </Pressable>
              <Pressable accessibilityRole="button" accessibilityState={{ disabled: !text.trim() || sending, busy: sending }}
                disabled={!text.trim() || sending} onPress={send}
                style={{ minHeight: 44, paddingHorizontal: 18, borderRadius: 22, justifyContent: 'center', flexDirection: 'row', gap: 6,
                  alignItems: 'center', backgroundColor: !text.trim() || sending ? tc('#c9b8e6') : tc('#8200d9') }}>
                {sending ? <ActivityIndicator color="#fff" /> : null}
                <Text style={{ color: '#fff', fontWeight: '900' }}>Gửi</Text>
              </Pressable>
            </View>
          </View>
        </View>
      </Modal>
    </View>
  );
}
