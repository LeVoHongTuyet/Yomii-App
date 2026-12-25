import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, Alert, FlatList, Keyboard, KeyboardAvoidingView, Modal, Pressable, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { useLoad } from '../hooks/useLoad';
import { c as tc } from '../hooks/useTheme';
import CommentItem from './CommentItem';
import ReportSheet from './ReportSheet';
import Text from './ThemedText';

const purple = '#8200d9';
const PAGE = 20;

// GM20: bình luận riêng của từng chương, mở từ thanh dưới màn đọc
export default function ChapterComments({ chapter, visible, onClose }) {
  const { user, optional, postComment, deleteComment } = useAuth();
  const { bottom } = useSafeAreaInsets();
  const load = useCallback(() => optional(api.getChapterComments, chapter.id, 0, PAGE), [optional, chapter.id]);
  const { data, error, loading, reload } = useLoad(load, { enabled: visible });
  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);
  const [message, setMessage] = useState('');
  const [reporting, setReporting] = useState(null);
  const [removed, setRemoved] = useState(() => new Set());
  // Android tính cả bàn phím vào khoảng an toàn dưới đáy: lúc bàn phím mở thì không đệm thêm
  const [typing, setTyping] = useState(false);
  useEffect(() => {
    const show = Keyboard.addListener('keyboardDidShow', () => setTyping(true));
    const hide = Keyboard.addListener('keyboardDidHide', () => setTyping(false));
    return () => { show.remove(); hide.remove(); };
  }, []);

  async function send() {
    const content = draft.trim();
    if (!content || sending) return;
    setSending(true);
    setMessage('');
    try {
      const created = await postComment(chapter.storyId, content, { chapterId: chapter.id });
      setDraft('');
      if (created?.pending) setMessage('Bình luận có từ ngữ không phù hợp nên đang chờ kiểm duyệt.');
      reload();
    } catch (e) {
      setMessage(e.message);
    } finally {
      setSending(false);
    }
  }

  function remove(comment) {
    Alert.alert('Xóa bình luận?', comment.content, [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: () => deleteComment(comment.id)
        .then(() => setRemoved((prev) => new Set(prev).add(comment.id)))
        .catch((e) => Alert.alert('Chưa xóa được bình luận', e.message)) },
    ]);
  }

  const comments = (data || []).filter((c) => !removed.has(c.id));
  return (
    <Modal visible={visible} animationType="slide" transparent onRequestClose={onClose}>
      <KeyboardAvoidingView behavior="padding"
        style={{ flex: 1, justifyContent: 'flex-end', backgroundColor: 'rgba(0,0,0,0.4)' }}>
        <Pressable accessibilityRole="button" accessibilityLabel="Đóng bình luận" style={{ flex: 1 }} onPress={onClose} />
        <View style={{ maxHeight: '82%', borderTopLeftRadius: 22, borderTopRightRadius: 22, backgroundColor: tc('#fffcf8'),
          paddingBottom: typing ? 10 : Math.max(bottom, 10) }}>
          <ReportSheet target={reporting} onClose={() => setReporting(null)} />
          <View style={{ flexDirection: 'row', alignItems: 'center', padding: 14, borderBottomWidth: 1, borderColor: tc('#efe4ea') }}>
            <Text accessibilityRole="header" style={{ flex: 1, fontSize: 17, fontWeight: '900', color: tc('#3f0b52') }}>
              Bình luận chương {chapter.number}
            </Text>
            <Pressable accessibilityRole="button" accessibilityLabel="Đóng" onPress={onClose}
              style={{ width: 44, height: 44, alignItems: 'center', justifyContent: 'center' }}>
              <Ionicons name="close" size={24} color={tc('#3f0b52')} />
            </Pressable>
          </View>
          <FlatList
            data={comments}
            keyExtractor={(item) => String(item.id)}
            style={{ flexGrow: 0, flexShrink: 1 }}
            keyboardShouldPersistTaps="handled"
            contentContainerStyle={{ padding: 14, gap: 10 }}
            renderItem={({ item }) => (
              <CommentItem comment={item} storyId={chapter.storyId} chapterId={chapter.id} onDelete={remove}
                onReport={(c) => setReporting({ type: 'COMMENT', id: c.id, label: '“' + c.content + '”' })} />
            )}
            ListEmptyComponent={loading ? <ActivityIndicator color={tc(purple)} />
              : error ? (
                <Pressable accessibilityRole="button" onPress={reload} style={{ minHeight: 44, justifyContent: 'center' }}>
                  <Text style={{ color: tc(purple) }}>{error} Chạm để thử lại.</Text>
                </Pressable>
              ) : <Text style={{ color: tc('#85627c'), textAlign: 'center', paddingVertical: 20 }}>Chưa có bình luận cho chương này. Hãy là người đầu tiên!</Text>}
          />
          {user ? (
            <View style={{ paddingHorizontal: 14, gap: 6 }}>
              {message ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{message}</Text> : null}
              <View style={{ flexDirection: 'row', gap: 8, alignItems: 'flex-end' }}>
                <TextInput value={draft} onChangeText={setDraft} maxLength={255} multiline editable={!sending}
                  accessibilityLabel="Bình luận về chương này" placeholder="Bình luận về chương này…" placeholderTextColor={tc('#85627c')}
                  style={{ flex: 1, minHeight: 46, maxHeight: 110, paddingHorizontal: 12, paddingVertical: 10, borderRadius: 14, borderWidth: 1,
                    borderColor: tc('#e4cdde'), backgroundColor: tc('#fff'), color: tc('#2b1d33') }} />
                <Pressable accessibilityRole="button" accessibilityLabel="Gửi bình luận" disabled={sending || !draft.trim()} onPress={send}
                  style={{ width: 46, height: 46, borderRadius: 23, alignItems: 'center', justifyContent: 'center',
                    backgroundColor: sending || !draft.trim() ? tc('#b99ec9') : tc(purple) }}>
                  {sending ? <ActivityIndicator color="#fff" /> : <Ionicons name="send" size={19} color="#fff" />}
                </Pressable>
              </View>
            </View>
          ) : (
            <Pressable accessibilityRole="button" onPress={() => { onClose(); router.push('/login'); }}
              style={{ minHeight: 48, justifyContent: 'center', paddingHorizontal: 14 }}>
              <Text style={{ color: tc(purple), fontWeight: '700' }}>Đăng nhập để bình luận</Text>
            </Pressable>
          )}
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}
