import { Ionicons } from '@expo/vector-icons';
import { router, useFocusEffect } from 'expo-router';
import { useCallback, useRef, useState } from 'react';
import { ActivityIndicator, Image, Modal, Pressable, ScrollView, StyleSheet, Text, TextInput, View, useWindowDimensions } from 'react-native';

import { useAuth } from '../hooks/useAuth';
import { avatarTone, commentTime, initials, patchComment } from '../services/comments';

export const tone = {
  ink: '#2d0f45', text: '#3b2a45', muted: '#a493ad', soft: '#8a7593', purple: '#8a2fd6', deep: '#6a1fa8',
  tint: '#f1e4fd', line: '#eadff0', border: '#e6d3f3', danger: '#b4234a', paper: '#fffcf8',
};
export const MAX_COMMENT = 255;

export function goLogin(storyId) {
  router.push({ pathname: '/login', params: storyId ? { fromStory: storyId } : {} });
}

export function CommentAvatar({ comment, size = 36 }) {
  const box = { width: size, height: size, borderRadius: size / 2 };
  if (comment.avatar) return <Image source={{ uri: comment.avatar }} style={[box, { backgroundColor: tone.tint }]} />;
  const { bg, fg } = avatarTone(comment.username);
  return (
    <View style={[box, styles.center, { backgroundColor: bg }]}>
      <Text style={{ color: fg, fontWeight: '800', fontSize: size * 0.38 }}>{initials(comment)}</Text>
    </View>
  );
}

function YouBadge() {
  return <View style={styles.badge}><Text style={styles.badgeText}>Bạn</Text></View>;
}

function Stat({ icon, value, active, onPress, label }) {
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={label} accessibilityState={{ selected: !!active }}
      onPress={onPress} hitSlop={8} style={styles.stat}>
      <Ionicons name={icon} size={16} color={active ? tone.purple : tone.muted} />
      <Text style={[styles.meta, active && { color: tone.purple, fontWeight: '700' }]}>{value}</Text>
    </Pressable>
  );
}

function MoreButton({ onPress }) {
  return (
    <Pressable accessibilityRole="button" accessibilityLabel="Tùy chọn bình luận" onPress={onPress} hitSlop={10} style={styles.stat}>
      <Ionicons name="ellipsis-vertical" size={15} color={tone.muted} />
    </Pressable>
  );
}

// Thẻ bình luận cuộn ngang ở trang chi tiết truyện
export function CommentCard({ comment, width, onLike, onReply, onMenu, onOpen }) {
  return (
    <View style={[styles.card, { width }]}>
      <View style={styles.cardHead}>
        <CommentAvatar comment={comment} size={34} />
        <View style={{ flex: 1, minWidth: 0 }}>
          <Text numberOfLines={1} style={styles.name}>{comment.username}</Text>
          {!!comment.displayName && <Text numberOfLines={1} style={styles.subName}>{comment.displayName}</Text>}
        </View>
        {comment.mine && <YouBadge />}
      </View>
      <Pressable accessibilityRole="button" accessibilityHint="Mở tất cả bình luận" onPress={onOpen} style={{ flex: 1 }}>
        <Text numberOfLines={6} style={styles.cardBody}>{comment.content}</Text>
      </Pressable>
      <View style={styles.footer}>
        <Text style={[styles.meta, { flex: 1 }]} numberOfLines={1}>{commentTime(comment.createdAt)}</Text>
        <MoreButton onPress={onMenu} />
        <Stat icon="chatbubble-ellipses-outline" value={comment.replyCount} onPress={onReply}
          label={`${comment.replyCount} trả lời, bấm để trả lời`} />
        <Stat icon={comment.liked ? 'thumbs-up' : 'thumbs-up-outline'} value={comment.likeCount} active={comment.liked}
          onPress={onLike} label={`${comment.likeCount} lượt thích`} />
      </View>
    </View>
  );
}

// Một dòng trong màn hình tất cả bình luận; trả lời thì nhỏ hơn và lùi vào
export function CommentRow({ comment, reply, last, onLike, onReply, onMenu, children }) {
  return (
    <View style={[styles.row, !last && !reply && styles.rowLine, reply && { paddingVertical: 8 }]}>
      <CommentAvatar comment={comment} size={reply ? 28 : 36} />
      <View style={{ flex: 1, minWidth: 0 }}>
        <View style={[styles.inline, { gap: 6 }]}>
          <Text numberOfLines={1} style={[styles.name, { flexShrink: 1 }]}>{comment.username}</Text>
          {comment.mine && <YouBadge />}
        </View>
        {!!comment.displayName && <Text numberOfLines={1} style={styles.subName}>{comment.displayName}</Text>}
        <Text style={styles.body}>{comment.content}</Text>
        <View style={[styles.inline, { marginTop: 6, gap: 14 }]}>
          <Text style={[styles.meta, { flex: 1 }]} numberOfLines={1}>
            {commentTime(comment.createdAt)}{comment.edited ? ' · Đã sửa' : ''}
          </Text>
          <MoreButton onPress={onMenu} />
          <Stat icon="chatbubble-ellipses-outline" value={reply ? 'Trả lời' : comment.replyCount} onPress={onReply}
            label="Trả lời bình luận" />
          <Stat icon={comment.liked ? 'thumbs-up' : 'thumbs-up-outline'} value={comment.likeCount} active={comment.liked}
            onPress={onLike} label={`${comment.likeCount} lượt thích`} />
        </View>
        {children}
      </View>
    </View>
  );
}

const reasons = ['Spam, quảng cáo', 'Ngôn từ xúc phạm', 'Tiết lộ nội dung truyện', 'Nội dung không phù hợp'];

// Thích, xóa, báo cáo dùng chung cho thẻ nổi bật và màn hình tất cả bình luận.
// update(id, change) sửa bình luận trong danh sách; removed(comment) khi xóa xong.
export function useCommentActions({ update, removed, storyId }) {
  const { user, likeComment, deleteComment, reportComment } = useAuth();
  const [sheet, setSheet] = useState(null); // { comment, step: 'menu' | 'delete' | 'report' | 'message', text }
  const [busy, setBusy] = useState(false);
  const pending = useRef(new Set());

  async function toggleLike(comment) {
    if (!user) return goLogin(storyId);
    if (pending.current.has(comment.id)) return;
    pending.current.add(comment.id);
    const enabled = !comment.liked;
    update(comment.id, { liked: enabled, likeCount: Math.max(0, comment.likeCount + (enabled ? 1 : -1)) });
    try {
      const result = await likeComment(comment.id, enabled);
      update(comment.id, { liked: result.liked, likeCount: result.likeCount });
    } catch (e) {
      update(comment.id, { liked: comment.liked, likeCount: comment.likeCount });
      setSheet({ comment, step: 'message', text: e.message });
    } finally {
      pending.current.delete(comment.id);
    }
  }

  async function run(action, done) {
    setBusy(true);
    try {
      await action();
      done();
    } catch (e) {
      setSheet((s) => ({ ...s, step: 'message', text: e.message }));
    } finally {
      setBusy(false);
    }
  }

  const comment = sheet?.comment;
  const close = () => !busy && setSheet(null);
  const menu = (
    <Modal visible={!!sheet} transparent animationType="fade" onRequestClose={close}>
      <View style={styles.backdrop}>
        <Pressable accessibilityRole="button" accessibilityLabel="Đóng" style={StyleSheet.absoluteFill} onPress={close} />
        <View style={styles.sheet}>
          {sheet?.step === 'menu' && <>
            <Text numberOfLines={2} style={styles.sheetQuote}>“{comment.content}”</Text>
            {comment.mine
              ? <SheetItem icon="trash-outline" label="Xóa bình luận" danger onPress={() => setSheet({ comment, step: 'delete' })} />
              : <SheetItem icon="flag-outline" label="Báo cáo bình luận"
                  onPress={() => (user ? setSheet({ comment, step: 'report' }) : (setSheet(null), goLogin(storyId)))} />}
            <SheetItem icon="close" label="Hủy" onPress={close} />
          </>}
          {sheet?.step === 'delete' && <>
            <Text style={styles.sheetTitle}>Xóa bình luận này?</Text>
            <Text style={styles.sheetText}>
              {comment.replyCount ? `Các câu trả lời (${comment.replyCount}) cũng sẽ bị ẩn. ` : ''}Bạn không thể hoàn tác.
            </Text>
            <View style={[styles.inline, { gap: 10, marginTop: 8 }]}>
              <SheetButton label="Hủy" onPress={close} />
              <SheetButton label={busy ? 'Đang xóa…' : 'Xóa'} danger disabled={busy}
                onPress={() => run(() => deleteComment(comment.id), () => { setSheet(null); removed(comment); })} />
            </View>
          </>}
          {sheet?.step === 'report' && <>
            <Text style={styles.sheetTitle}>Lý do báo cáo</Text>
            {reasons.map((reason) => (
              <SheetItem key={reason} icon="alert-circle-outline" label={reason} disabled={busy}
                onPress={() => run(() => reportComment(comment.id, reason),
                  () => setSheet({ comment, step: 'message', text: 'Cảm ơn bạn đã báo cáo. Quản trị viên sẽ xem xét bình luận này.' }))} />
            ))}
            {busy && <ActivityIndicator color={tone.purple} style={{ marginTop: 6 }} />}
          </>}
          {sheet?.step === 'message' && <>
            <Text accessibilityLiveRegion="polite" style={[styles.sheetText, { color: tone.ink }]}>{sheet.text}</Text>
            <SheetButton label="Đóng" onPress={close} />
          </>}
        </View>
      </View>
    </Modal>
  );

  return { toggleLike, openMenu: (c) => setSheet({ comment: c, step: 'menu' }), menu };
}

function SheetItem({ icon, label, danger, onPress, disabled }) {
  return (
    <Pressable accessibilityRole="button" disabled={disabled} onPress={onPress} style={styles.sheetItem}>
      <Ionicons name={icon} size={19} color={danger ? tone.danger : tone.deep} />
      <Text style={{ color: danger ? tone.danger : tone.ink, fontSize: 15, fontWeight: '600' }}>{label}</Text>
    </Pressable>
  );
}

function SheetButton({ label, danger, onPress, disabled }) {
  return (
    <Pressable accessibilityRole="button" disabled={disabled} onPress={onPress}
      style={[styles.sheetButton, danger ? { backgroundColor: tone.danger } : { backgroundColor: tone.tint }]}>
      <Text style={{ color: danger ? '#fff' : tone.deep, fontWeight: '800' }}>{label}</Text>
    </Pressable>
  );
}

// Ô viết bình luận gọn: chưa đăng nhập thì mời đăng nhập
export function Composer({ storyId, onPosted, replyTo, onCancelReply, inputRef, autoFocus }) {
  const { user, ready, postComment } = useAuth();
  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  if (!ready) return null;
  if (!user) {
    return (
      <Pressable accessibilityRole="button" onPress={() => goLogin(storyId)} style={[styles.composer, { paddingVertical: 12 }]}>
        <Ionicons name="log-in-outline" size={17} color={tone.deep} />
        <Text style={{ color: tone.deep, fontWeight: '700' }}>Đăng nhập để bình luận</Text>
      </Pressable>
    );
  }
  const content = draft.trim();
  async function submit() {
    if (!content || sending) return;
    setSending(true);
    setError('');
    try {
      const comment = await postComment(storyId, content, replyTo?.id);
      setDraft('');
      onPosted?.(comment);
    } catch (e) {
      setError(e.message);
    } finally {
      setSending(false);
    }
  }
  return (
    <View style={{ gap: 6 }}>
      {replyTo && (
        <View style={[styles.inline, { gap: 6, paddingHorizontal: 6 }]}>
          <Text numberOfLines={1} style={[styles.meta, { flex: 1 }]}>Đang trả lời <Text style={{ color: tone.deep, fontWeight: '700' }}>@{replyTo.username}</Text></Text>
          <Pressable accessibilityRole="button" accessibilityLabel="Bỏ trả lời" hitSlop={10} onPress={onCancelReply}>
            <Ionicons name="close-circle" size={18} color={tone.muted} />
          </Pressable>
        </View>
      )}
      <View style={styles.composer}>
        <Ionicons name="pencil" size={15} color={tone.muted} />
        <TextInput ref={inputRef} accessibilityLabel="Nội dung bình luận" value={draft} onChangeText={setDraft}
          placeholder={replyTo ? 'Viết câu trả lời…' : 'Viết bình luận…'} placeholderTextColor={tone.muted}
          maxLength={MAX_COMMENT} multiline editable={!sending} autoFocus={autoFocus}
          style={styles.input} />
        {draft.length > MAX_COMMENT - 40 && <Text style={styles.meta}>{draft.length}/{MAX_COMMENT}</Text>}
        <Pressable accessibilityRole="button" accessibilityLabel="Gửi bình luận" disabled={!content || sending}
          onPress={submit} style={[styles.send, (!content || sending) && { backgroundColor: '#cdb6e3' }]}>
          {sending ? <ActivityIndicator size="small" color="#fff" /> : <Ionicons name="send" size={14} color="#fff" />}
        </Pressable>
      </View>
      {!!error && <Text accessibilityLiveRegion="polite" style={{ color: tone.danger, paddingHorizontal: 6 }}>{error}</Text>}
    </View>
  );
}

export function openAllComments(storyId, extra = {}) {
  router.push({ pathname: '/comments/[id]', params: { id: storyId, ...extra } });
}

// Phần "Bình luận nổi bật" ở trang chi tiết truyện: thẻ cuộn ngang, nhiều lượt thích trước
export function FeaturedComments({ storyId }) {
  const { width } = useWindowDimensions();
  const { getComments } = useAuth();
  const [state, setState] = useState({ items: [], total: 0, loading: true, error: '' });
  const request = useRef(0);

  const load = useCallback(() => {
    const id = ++request.current;
    setState((s) => ({ ...s, loading: true, error: '' }));
    getComments(storyId, { sort: 'top', size: 6 })
      .then((page) => id === request.current && setState({ items: page.items, total: page.total, loading: false, error: '' }))
      .catch((e) => id === request.current && setState((s) => ({ ...s, loading: false, error: e.message })));
  }, [getComments, storyId]);

  // Tải khi mở và mỗi lần quay lại từ màn hình tất cả bình luận
  useFocusEffect(load);

  const update = (id, change) => setState((s) => ({ ...s, items: patchComment(s.items, id, change) }));
  const { toggleLike, openMenu, menu } = useCommentActions({
    storyId, update,
    removed: (c) => setState((s) => ({ ...s, items: s.items.filter((x) => x.id !== c.id), total: Math.max(0, s.total - 1 - c.replyCount) })),
  });
  const cardWidth = Math.min(width * 0.74, 300);

  return (
    <View style={{ gap: 12 }}>
      <View style={styles.inline}>
        <Text style={styles.heading}>Bình luận nổi bật</Text>
        <Pressable accessibilityRole="button" onPress={() => openAllComments(storyId)} style={[styles.inline, { minHeight: 40 }]}>
          <Text style={{ color: tone.soft, fontSize: 13 }}>Tổng {state.total} bình luận</Text>
          <Ionicons name="chevron-forward" size={15} color={tone.soft} />
        </Pressable>
      </View>
      {state.loading && !state.items.length ? <ActivityIndicator color={tone.purple} style={{ marginVertical: 24 }} />
        : state.error && !state.items.length ? (
          <Pressable accessibilityRole="button" onPress={load} style={{ minHeight: 44, justifyContent: 'center' }}>
            <Text style={{ color: tone.deep }}>Không tải được bình luận. Bấm để thử lại</Text>
          </Pressable>
        ) : !state.items.length ? (
          <View style={styles.empty}>
            <Ionicons name="chatbubbles-outline" size={26} color="#c3a6dd" />
            <Text style={{ color: tone.soft }}>Chưa có bình luận nào. Hãy là người đầu tiên!</Text>
          </View>
        ) : (
          <ScrollView horizontal showsHorizontalScrollIndicator={false} snapToInterval={cardWidth + 10}
            decelerationRate="fast" style={{ marginHorizontal: -18 }} contentContainerStyle={{ paddingHorizontal: 18, gap: 10 }}>
            {state.items.map((c) => (
              <CommentCard key={c.id} comment={c} width={cardWidth} onLike={() => toggleLike(c)} onMenu={() => openMenu(c)}
                onOpen={() => openAllComments(storyId)}
                onReply={() => openAllComments(storyId, { replyTo: c.id, replyName: c.username })} />
            ))}
          </ScrollView>
        )}
      <Composer storyId={storyId} onPosted={(c) => setState((s) => ({ ...s, items: [c, ...s.items], total: s.total + 1 }))} />
      {menu}
    </View>
  );
}

const styles = StyleSheet.create({
  center: { alignItems: 'center', justifyContent: 'center' },
  inline: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  heading: { fontSize: 20, fontWeight: '900', color: tone.ink },
  name: { color: tone.ink, fontWeight: '800', fontSize: 14 },
  subName: { color: tone.muted, fontSize: 11.5, marginTop: 1 },
  meta: { color: tone.muted, fontSize: 12 },
  body: { color: tone.text, fontSize: 14, lineHeight: 21, marginTop: 4 },
  badge: { backgroundColor: tone.tint, borderRadius: 8, paddingHorizontal: 7, paddingVertical: 1 },
  badgeText: { color: tone.deep, fontSize: 11, fontWeight: '700' },
  stat: { flexDirection: 'row', alignItems: 'center', gap: 3, minHeight: 28 },
  card: {
    height: 228, padding: 14, borderRadius: 18, backgroundColor: '#fff', borderWidth: 1, borderColor: tone.border,
    shadowColor: '#5b2a86', shadowOpacity: 0.08, shadowRadius: 10, shadowOffset: { width: 0, height: 4 }, elevation: 2,
  },
  cardHead: { flexDirection: 'row', alignItems: 'center', gap: 9, marginBottom: 9 },
  cardBody: { color: tone.text, fontSize: 13.5, lineHeight: 21 },
  footer: { flexDirection: 'row', alignItems: 'center', gap: 12, marginTop: 8 },
  row: { flexDirection: 'row', gap: 10, paddingVertical: 12 },
  rowLine: { borderBottomWidth: StyleSheet.hairlineWidth, borderColor: '#dccbe6' },
  empty: { alignItems: 'center', gap: 6, paddingVertical: 20, borderRadius: 16, backgroundColor: '#faf4fd' },
  composer: {
    flexDirection: 'row', alignItems: 'center', gap: 9, backgroundColor: '#fff', borderWidth: 1, borderColor: '#e3d3ef',
    borderRadius: 22, paddingVertical: 5, paddingLeft: 13, paddingRight: 5,
  },
  input: { flex: 1, minHeight: 34, maxHeight: 110, paddingVertical: 7, color: tone.ink, fontSize: 14, outlineStyle: 'none' },
  send: { width: 32, height: 32, borderRadius: 16, backgroundColor: tone.purple, alignItems: 'center', justifyContent: 'center' },
  backdrop: { flex: 1, backgroundColor: 'rgba(30,10,45,0.42)', justifyContent: 'flex-end' },
  sheet: { backgroundColor: '#fff', borderTopLeftRadius: 22, borderTopRightRadius: 22, padding: 18, paddingBottom: 30, gap: 4 },
  sheetQuote: { color: tone.soft, fontStyle: 'italic', marginBottom: 6 },
  sheetTitle: { color: tone.ink, fontSize: 17, fontWeight: '800', marginBottom: 4 },
  sheetText: { color: tone.soft, fontSize: 14, lineHeight: 21, marginBottom: 6 },
  sheetItem: { flexDirection: 'row', alignItems: 'center', gap: 12, minHeight: 48 },
  sheetButton: { flex: 1, minHeight: 46, borderRadius: 23, alignItems: 'center', justifyContent: 'center', marginTop: 6 },
});
