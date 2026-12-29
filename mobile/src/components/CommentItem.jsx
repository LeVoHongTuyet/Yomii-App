import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import { useState } from 'react';
import { ActivityIndicator, Alert, Image, Pressable, TextInput, View } from 'react-native';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';
import { commenterLabel } from '../services/badges';
import { timeAgo } from '../services/timeAgo';
import BadgeChip from './BadgeChip';
import Text from './ThemedText';

const purple = '#8200d9';
const ink = '#2b1d33';
const row = { flexDirection: 'row', alignItems: 'center' };
const center = { alignItems: 'center', justifyContent: 'center' };

// Một bình luận: thích, trả lời một cấp và xem các trả lời (GM15).
// reply = true khi đây là một câu trả lời (không có nút xem trả lời).
export default function CommentItem({ comment, storyId, chapterId, reply = false, onReport, onDelete, deleting }) {
  const { user, authed, optional, postComment } = useAuth();
  const [likes, setLikes] = useState({ count: comment.likes ?? 0, liked: !!comment.liked });
  const [liking, setLiking] = useState(false);
  const [replies, setReplies] = useState(null);
  const [loadingReplies, setLoadingReplies] = useState(false);
  const [open, setOpen] = useState(false);
  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  const [replyCount, setReplyCount] = useState(comment.replies ?? 0);
  const [gone, setGone] = useState(false);
  const mine = user && comment.username === user.username;
  const c = comment;

  async function toggleLike() {
    if (!user) return router.push('/login');
    if (liking) return;
    setLiking(true);
    const next = !likes.liked;
    setLikes((s) => ({ count: s.count + (next ? 1 : -1), liked: next }));
    try {
      const state = await authed(api.likeComment, c.id, next);
      setLikes({ count: state.likes, liked: state.liked });
    } catch (e) {
      setLikes((s) => ({ count: s.count + (next ? -1 : 1), liked: !next }));
      Alert.alert('Chưa thích được', e.message);
    } finally {
      setLiking(false);
    }
  }

  // Báo cáo hoặc chặn người viết: chặn rồi thì bình luận của họ không hiện với mình nữa
  function more() {
    const who = c.name || c.username;
    Alert.alert(who, undefined, [
      { text: 'Báo cáo bình luận', onPress: () => onReport?.(c) },
      { text: 'Chặn người này', style: 'destructive', onPress: () => {
        if (!user) return router.push('/login');
        Alert.alert('Chặn ' + who + '?', 'Bạn sẽ không thấy bình luận, trả lời của người này và không nhận thông báo khi họ trả lời bạn. Bỏ chặn trong Cài đặt.', [
          { text: 'Hủy', style: 'cancel' },
          { text: 'Chặn', style: 'destructive', onPress: async () => {
            try {
              await authed(api.blockUser, c.username);
              setGone(true);
            } catch (e) {
              Alert.alert('Chưa chặn được', e.message);
            }
          } },
        ]);
      } },
      { text: 'Đóng', style: 'cancel' },
    ]);
  }

  async function showReplies() {
    if (replies) return setReplies(null);
    setLoadingReplies(true);
    try {
      setReplies(await optional(api.getReplies, c.id));
    } catch (e) {
      Alert.alert('Chưa tải được trả lời', e.message);
    } finally {
      setLoadingReplies(false);
    }
  }

  async function send() {
    const content = draft.trim();
    if (!content || sending) return;
    setSending(true);
    setError('');
    try {
      const created = await postComment(storyId, content, { parentId: c.id, ...(chapterId ? { chapterId } : {}) });
      setDraft('');
      setOpen(false);
      setReplyCount((n) => n + 1);
      setReplies((list) => [...(list || []), created]);
      if (created.pending) Alert.alert('Đang chờ duyệt', 'Trả lời có từ ngữ không phù hợp nên sẽ hiện sau khi được kiểm duyệt.');
    } catch (e) {
      setError(e.message);
    } finally {
      setSending(false);
    }
  }

  if (gone) return null;

  return (
    <View style={{ gap: 6 }}>
      <View style={[row, { padding: reply ? 10 : 13, borderRadius: 15, backgroundColor: tc(reply ? '#faf1f8' : '#f5e8f3'), gap: 10, alignItems: 'flex-start' }]}>
        {c.avatar ? <Image source={{ uri: c.avatar }} accessibilityIgnoresInvertColors
          style={{ width: reply ? 30 : 38, height: reply ? 30 : 38, borderRadius: 19, backgroundColor: tc('#e8d3ec') }} />
          : <Ionicons name="person-circle" size={reply ? 30 : 38} color={tc('#b577bf')} />}
        <View style={{ flex: 1 }}>
          <View style={[row, { flexWrap: 'wrap', columnGap: 8, rowGap: 0 }]}>
            <Text accessibilityLabel={commenterLabel(c)} style={{ color: tc('#791075'), fontWeight: '800', flexShrink: 1 }}>{c.name || c.username}</Text>
            {c.author ? (
              <View accessibilityLabel="Tác giả của truyện" style={{ paddingHorizontal: 7, paddingVertical: 1, borderRadius: 8, backgroundColor: tc('#fdeedc') }}>
                <Text style={{ fontSize: 11, fontWeight: '900', color: tc('#c2410c') }}>Tác giả</Text>
              </View>
            ) : null}
            <BadgeChip comment={c} />
            {timeAgo(c.createdAt) ? <Text style={{ color: tc('#85627c'), fontSize: 12 }}>{timeAgo(c.createdAt)}</Text> : null}
          </View>
          <Text style={{ color: tc(c.hidden ? '#85627c' : ink), lineHeight: 21 }}>{c.content}</Text>
          {c.hidden && (
            <View style={[row, { gap: 4, marginTop: 4 }]}>
              <Ionicons name={c.pending ? 'time-outline' : 'eye-off-outline'} size={14} color={tc('#9f2340')} />
              <Text style={{ color: tc('#9f2340'), fontSize: 12, fontWeight: '700' }}>
                {c.pending ? 'Đang chờ kiểm duyệt · chỉ bạn thấy' : 'Đã bị ẩn · chỉ bạn thấy'}
              </Text>
            </View>
          )}
          {!c.hidden && (
            <View style={[row, { gap: 14, marginTop: 2 }]}>
              <Pressable accessibilityRole="button" accessibilityState={{ selected: likes.liked, busy: liking }}
                accessibilityLabel={`${likes.liked ? 'Bỏ thích' : 'Thích'} bình luận, ${likes.count} lượt thích`}
                onPress={toggleLike} style={[row, { gap: 4, minHeight: 36 }]}>
                <Ionicons name={likes.liked ? 'heart' : 'heart-outline'} size={17} color={tc(likes.liked ? '#e0436e' : '#85627c')} />
                <Text style={{ color: tc('#85627c'), fontSize: 13, fontWeight: '700' }}>{likes.count || 'Thích'}</Text>
              </Pressable>
              {!reply && (
                <Pressable accessibilityRole="button" accessibilityState={{ expanded: open }}
                  onPress={() => (user ? setOpen(!open) : router.push('/login'))} style={[row, { gap: 4, minHeight: 36 }]}>
                  <Ionicons name="chatbubble-outline" size={16} color={tc('#85627c')} />
                  <Text style={{ color: tc('#85627c'), fontSize: 13, fontWeight: '700' }}>Trả lời</Text>
                </Pressable>
              )}
            </View>
          )}
        </View>
        {!mine && onReport && (
          <Pressable accessibilityRole="button" accessibilityLabel={'Báo cáo hoặc chặn ' + (c.name || c.username)}
            onPress={more} hitSlop={6} style={{ width: 40, height: 40, margin: -6, ...center }}>
            <Ionicons name="ellipsis-vertical" size={18} color={tc('#a0869b')} />
          </Pressable>
        )}
        {mine && onDelete && (
          <Pressable accessibilityRole="button" accessibilityLabel="Xóa bình luận của bạn"
            accessibilityState={{ busy: deleting }} disabled={deleting} onPress={() => onDelete(c)} hitSlop={6}
            style={{ width: 40, height: 40, margin: -6, ...center, opacity: deleting ? 0.4 : 1 }}>
            <Ionicons name="trash-outline" size={20} color={tc('#9f2340')} />
          </Pressable>
        )}
      </View>
      {!reply && open && (
        <View style={{ marginLeft: 36, gap: 6 }}>
          <TextInput accessibilityLabel={`Trả lời ${c.name || c.username}`} placeholder={`Trả lời ${c.name || c.username}…`}
            placeholderTextColor={tc('#85627c')} value={draft} onChangeText={setDraft} maxLength={255} editable={!sending} multiline
            style={{ minHeight: 52, padding: 10, borderRadius: 12, borderWidth: 1, borderColor: tc('#e4cdde'),
              backgroundColor: tc('#fff'), color: tc(ink), textAlignVertical: 'top' }} />
          {error ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{error}</Text> : null}
          <Pressable accessibilityRole="button" disabled={sending || !draft.trim()} onPress={send}
            style={{ alignSelf: 'flex-end', minHeight: 40, paddingHorizontal: 14, borderRadius: 20, justifyContent: 'center',
              backgroundColor: sending || !draft.trim() ? tc('#85627c') : tc(purple) }}>
            <Text style={{ color: '#fff', fontWeight: '700' }}>{sending ? 'Đang gửi…' : 'Gửi trả lời'}</Text>
          </Pressable>
        </View>
      )}
      {!reply && replyCount > 0 && (
        <Pressable accessibilityRole="button" accessibilityState={{ expanded: !!replies, busy: loadingReplies }}
          onPress={showReplies} style={[row, { marginLeft: 36, gap: 6, minHeight: 36 }]}>
          {loadingReplies ? <ActivityIndicator size="small" color={tc(purple)} />
            : <Ionicons name={replies ? 'chevron-up' : 'return-down-forward'} size={15} color={tc(purple)} />}
          <Text style={{ color: tc(purple), fontWeight: '700', fontSize: 13 }}>
            {replies ? 'Ẩn trả lời' : `Xem ${replyCount} trả lời`}
          </Text>
        </Pressable>
      )}
      {!reply && replies && (
        <View style={{ marginLeft: 36, gap: 6 }}>
          {replies.map((r) => (
            <CommentItem key={r.id} comment={r} storyId={storyId} chapterId={chapterId} reply onReport={onReport} />
          ))}
        </View>
      )}
    </View>
  );
}
