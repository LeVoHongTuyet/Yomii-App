import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import { useState } from 'react';
import { ActivityIndicator, Alert, KeyboardAvoidingView, Modal, Platform, Pressable, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Text from './ThemedText';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';
import { reasonsFor } from '../services/community';

// GM4: hộp chọn lý do báo cáo một truyện hoặc một bình luận.
// target: { type: 'STORY' | 'COMMENT' | 'REVIEW', id, label } — null thì đóng.
export default function ReportSheet({ target, onClose }) {
  const { user, reportContent } = useAuth();
  const { bottom } = useSafeAreaInsets();
  const [reason, setReason] = useState(null);
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);

  function close() {
    if (busy) return;
    setReason(null);
    setNote('');
    onClose();
  }

  async function send() {
    if (!user) {
      close();
      router.push('/login');
      return;
    }
    setBusy(true);
    try {
      await reportContent({ type: target.type, targetId: target.id, reason, note: note.trim() || null });
      setBusy(false);
      close();
      Alert.alert('Đã gửi báo cáo', 'Cảm ơn bạn. Yomii sẽ xem xét và báo kết quả trong mục Thông báo.');
    } catch (e) {
      setBusy(false);
      Alert.alert('Chưa gửi được báo cáo', e.message);
    }
  }

  const reasons = target ? reasonsFor(target.type) : [];
  return (
    <Modal visible={!!target} transparent animationType="slide" onRequestClose={close}>
      <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined}
        style={{ flex: 1, justifyContent: 'flex-end', backgroundColor: '#16042066' }}>
        <Pressable accessibilityRole="button" accessibilityLabel="Đóng" style={{ flex: 1 }} onPress={close} />
        <View style={{ backgroundColor: tc('#fffcf8'), borderTopLeftRadius: 26, borderTopRightRadius: 26,
          padding: 20, paddingBottom: bottom + 16, gap: 6 }}>
          <View style={{ flexDirection: 'row', alignItems: 'center' }}>
            <Text style={{ flex: 1, fontSize: 20, fontWeight: '800', color: tc('#480939') }}>
              {target?.type === 'COMMENT' ? 'Báo cáo bình luận' : target?.type === 'REVIEW' ? 'Báo cáo cảm nhận' : 'Báo cáo truyện'}
            </Text>
            <Pressable accessibilityRole="button" accessibilityLabel="Đóng" onPress={close} hitSlop={8}
              style={{ width: 44, height: 44, alignItems: 'center', justifyContent: 'center' }}>
              <Ionicons name="close" size={24} color={tc('#480939')} />
            </Pressable>
          </View>
          {!!target?.label && <Text numberOfLines={2} style={{ color: tc('#85627c'), marginBottom: 6 }}>{target.label}</Text>}
          {reasons.map(r => {
            const chosen = reason === r.key;
            return (
              <Pressable key={r.key} accessibilityRole="radio" accessibilityState={{ checked: chosen }}
                onPress={() => setReason(r.key)}
                style={{ flexDirection: 'row', alignItems: 'center', gap: 12, minHeight: 48 }}>
                <Ionicons name={chosen ? 'radio-button-on' : 'radio-button-off'} size={22} color={tc('#8200d9')} />
                <Text style={{ fontSize: 16, color: tc('#30152f') }}>{r.label}</Text>
              </Pressable>
            );
          })}
          <TextInput value={note} onChangeText={setNote} maxLength={255} multiline
            placeholder="Ghi chú thêm (không bắt buộc)" placeholderTextColor={tc('#a0869b')}
            accessibilityLabel="Ghi chú thêm"
            style={{ minHeight: 64, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), padding: 12,
              color: tc('#30152f'), fontSize: 15, textAlignVertical: 'top', marginTop: 6 }} />
          <Pressable accessibilityRole="button" disabled={!reason || busy} onPress={send}
            accessibilityState={{ disabled: !reason || busy, busy }}
            style={{ marginTop: 10, minHeight: 50, borderRadius: 26, alignItems: 'center', justifyContent: 'center',
              backgroundColor: !reason ? tc('#c9b3d6') : tc('#8200d9') }}>
            {busy ? <ActivityIndicator color="#fff" />
              : <Text style={{ color: '#fff', fontWeight: '800', fontSize: 16 }}>{user ? 'Gửi báo cáo' : 'Đăng nhập để báo cáo'}</Text>}
          </Pressable>
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}
