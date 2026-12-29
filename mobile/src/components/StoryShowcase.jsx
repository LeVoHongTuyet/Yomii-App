import { Ionicons } from '@expo/vector-icons';
import { LinearGradient } from 'expo-linear-gradient';
import { router } from 'expo-router';
import { useCallback, useRef, useState } from 'react';
import { Alert, Image, Platform, Pressable, ScrollView, StyleSheet, TextInput, View } from 'react-native';
import Text from './ThemedText';
import * as api from '../data/api';
import { getStories } from '../data/api';
import ReportSheet from './ReportSheet';
import CommentItem from './CommentItem';
import { timeAgo } from '../services/timeAgo';
import { ratingText, starIcons } from '../services/community';
import { useLoad } from '../hooks/useLoad';
import { useAuth } from '../hooks/useAuth';
import { storyTypeName } from '../services/storyType';
import { c as tc, themed } from '../hooks/useTheme';

export const ink = '#480c40', purple = '#7019bc', paper = '#fff9f5';
const mascot = require('../../assets/story-mascot.png');
const center = { alignItems: 'center', justifyContent: 'center' };
const row = { flexDirection: 'row', alignItems: 'center', gap: 6 };
const heading = themed(() => ({ fontSize: 20, fontWeight: '800', color: tc(ink) }));
const shadow = themed(() => ({ shadowColor: tc('#340635'), shadowOpacity: 0.28, shadowRadius: 9, shadowOffset: { width: 0, height: 5 }, elevation: 6 }));

function views(n) {
  if (n < 1000) return String(n);
  return (n / (n >= 1e6 ? 1e6 : 1000)).toLocaleString('vi-VN', { maximumFractionDigits: 1 }) + (n >= 1e6 ? 'M' : 'K');
}

function updated(value) {
  if (!value) return '—';
  const date = new Date(value);
  if (isNaN(date.getTime())) return '—';
  const days = Math.floor((Date.now() - date.getTime()) / 86400000);
  return days < 1 ? 'Hôm nay' : days < 7 ? days + ' ngày trước' : date.toLocaleDateString('vi-VN');
}

function Cover({ story, style }) {
  const [failed, setFailed] = useState(false);
  return (
    <LinearGradient colors={[tc('#854bad'), tc('#361747')]} style={[center, { overflow: 'hidden', borderRadius: 12 }, style]}>
      {story.coverImage && !failed
        ? <Image source={{ uri: story.coverImage }} style={StyleSheet.absoluteFill} onError={() => setFailed(true)} />
        : <Text style={{ fontSize: 36, color: tc(paper), fontWeight: '900' }}>{story.title[0]}</Text>}
    </LinearGradient>
  );
}

export function Showcase({ story, book }) {
  const stats = [[views(story.viewCount), 'Lượt đọc'], [storyTypeName(story.type), 'Loại truyện'], [updated(story.updatedAt), 'Cập nhật']];
  return (
    <View style={{ alignItems: 'center' }}>
      <View style={{ width: '100%', alignItems: 'center', paddingTop: 15 }}>
        <View style={{ position: 'absolute', bottom: 0, width: '100%', height: 40, borderTopLeftRadius: 90, borderTopRightRadius: 90, backgroundColor: tc(paper) }} />
        <View collapsable={false} style={[shadow, { width: book, zIndex: 1, borderRadius: 12, backgroundColor: tc(paper), transform: [{ rotate: '-2deg' }] }]}>
          <Cover story={story} style={{ aspectRatio: 0.69, width: '100%', borderWidth: 1.5, borderColor: tc('#ffffffbc') }} />
          <LinearGradient colors={[tc('#310e6366'), tc('#ffffff73'), tc('#10062175'), tc('#ffffff00')]} start={{x:0,y:0}} end={{x:1,y:0}}
            style={{ position: 'absolute', left: 2, top: 4, bottom: 4, width: 17, borderRadius: 8 }} />
        </View>
        <Image source={mascot} resizeMode="contain" style={{
          position: 'absolute', zIndex: 2, elevation: 7, width: book * 0.82, height: book * 0.54,
          left: '50%', marginLeft: book * 0.29, bottom: -7,
        }} />
      </View>
      <Text style={{ ...heading, fontFamily: Platform.OS === 'ios' ? 'Georgia' : 'serif', fontSize: 25, textAlign: 'center', marginHorizontal: 16, marginTop: 15 }}>{story.title}</Text>
      <View style={[row, { paddingHorizontal: 20, marginTop: 7 }]}>
        {!!story.authorName && (
          // GM18: bấm tên tác giả xem mọi truyện của tác giả
          <Pressable accessibilityRole="link" accessibilityLabel={`Tác giả ${story.authorName}, xem các truyện khác`}
            onPress={() => router.push({ pathname: '/author', params: { name: story.authorName } })}
            style={[row, { flexShrink: 1, minHeight: 44 }]}>
            <View style={[center, { borderRadius: 18, width: 29, height: 29, backgroundColor: tc('#f1ddfa') }]}>
              <Text style={{ color: tc(purple), fontWeight: '800' }}>{story.authorName[0]}</Text>
            </View>
            <Text numberOfLines={1} style={{ color: tc(ink), flexShrink: 1, fontWeight: '600', textDecorationLine: 'underline' }}>{story.authorName}</Text>
          </Pressable>
        )}
        {story.byWriter ? (
          // Truyện do người đọc tự đăng, đã qua kiểm duyệt
          <View accessibilityLabel="Truyện do tác giả Yomii tự đăng"
            style={[row, { gap: 3, paddingHorizontal: 8, paddingVertical: 2, borderRadius: 10, backgroundColor: tc('#fdeedc') }]}>
            <Ionicons name="create-outline" size={13} color={tc('#c2410c')} />
            <Text style={{ fontSize: 12, fontWeight: '800', color: tc('#c2410c') }}>Tác giả Yomii</Text>
          </View>
        ) : null}
        <Ionicons name="ellipse" size={10} color={tc('#49cda0')} />
        <Text style={{ color: tc('#785174') }}>{story.status}</Text>
      </View>
      <View style={[row, { borderRadius: 22, borderColor: tc('#e5ac58'), borderWidth: 1, backgroundColor: tc('#fff0d6'), marginTop: 11, paddingVertical: 6, paddingHorizontal: 17 }]}>
        <Ionicons name="book" size={17} color={tc('#d88a16')} />
        <Text style={{ fontWeight: '700', color: tc('#915219') }}>{story.hasChapters ? 'Truyện nhiều chương' : 'Truyện ngắn'}</Text>
      </View>
      <View style={[row, { paddingVertical: 16 }]}>
        {stats.map(([value, label], i) => (
          <View key={label} style={{ alignItems: 'center', flex: 1, borderLeftWidth: i ? 1 : 0, borderColor: tc('#e5d2dc'), paddingHorizontal: 3 }}>
            <Text adjustsFontSizeToFit numberOfLines={1} style={{ color: tc(ink), fontSize: 17, fontWeight: '800' }}>{value}</Text>
            <Text style={{ color: tc('#896583'), fontSize: 13, marginTop: 3 }}>{label}</Text>
          </View>
        ))}
      </View>
    </View>
  );
}

const COMMENT_PAGE = 10;
const pill = { gap: 6, minHeight: 40, paddingHorizontal: 18, borderRadius: 22, borderWidth: 1.5 };

function Comments({ id, onCollapse }) {
  const [expanded, setExpanded] = useState(false);
  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState('');
  const { user, ready, postComment, deleteComment, getComments } = useAuth();
  const [reporting, setReporting] = useState(null);
  // Bình luận vừa xóa: ẩn ngay, không cần tải lại (giữ các trang đã tải thêm).
  const [removed, setRemoved] = useState(() => new Set());
  const [deleting, setDeleting] = useState(null);
  const load = useCallback(() => getComments(id, 0, COMMENT_PAGE), [id, getComments]);
  const { data, error, loading, reload } = useLoad(load);
  // Các trang tải thêm gắn với lần tải đầu; tải lại (vd. sau khi gửi) thì bỏ hết.
  const [extra, setExtra] = useState({ base: null, items: [], page: 0, done: false });
  const [busy, setBusy] = useState(false);
  const [moreError, setMoreError] = useState('');
  const pages = extra.base === data ? extra
    : { base: data, items: [], page: 0, done: (data?.length ?? 0) < COMMENT_PAGE };
  const seen = new Set();
  const comments = [...(data || []), ...pages.items]
    .filter(c => !removed.has(c.id) && !seen.has(c.id) && seen.add(c.id));

  function confirmDelete(comment) {
    Alert.alert('Xóa bình luận?', comment.content, [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: async () => {
        setDeleting(comment.id);
        try {
          await deleteComment(comment.id);
          setRemoved(prev => new Set(prev).add(comment.id));
          // Xóa hết những gì đang có mà server còn bình luận khác thì tải lại trang đầu.
          if (comments.length === 1 && !pages.done) reload();
        } catch (e) {
          Alert.alert('Chưa xóa được bình luận', e.message);
        } finally {
          setDeleting(null);
        }
      } },
    ]);
  }

  async function loadMore() {
    if (busy) return;
    setBusy(true);
    setMoreError('');
    try {
      const next = pages.page + 1;
      const items = await getComments(id, next, COMMENT_PAGE);
      setExtra({ base: data, items: [...pages.items, ...items], page: next, done: items.length < COMMENT_PAGE });
    } catch (e) {
      setMoreError(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function submit() {
    const content = draft.trim();
    if (!user || !content || sending) return;
    setSending(true);
    setSendError('');
    try {
      const created = await postComment(id, content);
      setDraft('');
      reload();
      // GA14: có từ cấm thì bình luận bị ẩn chờ duyệt
      if (created?.pending) setSendError('Bình luận có từ ngữ không phù hợp nên đang chờ kiểm duyệt.');
    } catch (e) {
      setSendError(e.message);
    } finally {
      setSending(false);
    }
  }

  return (
    <View style={{ borderTopWidth: 1, borderColor: tc('#ebdbe5'), paddingTop: 15, gap: 10 }}>
      <ReportSheet target={reporting} onClose={() => setReporting(null)} />
      <View style={[row, { justifyContent: 'space-between' }]}>
        <Text style={heading}>Bình luận mới</Text>
        {comments.length > 1 && <Pressable accessibilityRole="button" accessibilityState={{ expanded }}
          onPress={() => setExpanded(!expanded)} style={{ minHeight: 48, justifyContent: 'center' }}>
          <Text style={{ color: tc(purple) }}>{expanded ? 'Thu gọn' : 'Xem thêm ›'}</Text>
        </Pressable>}
      </View>
      {ready && (user ? (
        <View style={{ gap: 8 }}>
          <TextInput accessibilityLabel="Nội dung bình luận" placeholder="Viết bình luận…"
            placeholderTextColor={tc('#85627c')} value={draft} onChangeText={setDraft}
            maxLength={255} editable={!sending} multiline
            style={{ minHeight: 72, padding: 12, borderRadius: 12, borderWidth: 1,
              borderColor: tc('#e4cdde'), backgroundColor: tc('#fff'), color: tc(ink), textAlignVertical: 'top' }} />
          {sendError ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{sendError}</Text> : null}
          <Pressable accessibilityRole="button" disabled={sending || !draft.trim()} onPress={submit}
            style={{ alignSelf: 'flex-end', justifyContent: 'center', minHeight: 48, paddingHorizontal: 16,
              borderRadius: 24, backgroundColor: sending || !draft.trim() ? tc('#85627c') : tc(purple) }}>
            <Text style={{ color: tc('#fff'), fontWeight: '700' }}>{sending ? 'Đang gửi…' : 'Gửi bình luận'}</Text>
          </Pressable>
        </View>
      ) : (
        <Pressable accessibilityRole="button" style={{ minHeight: 48, justifyContent: 'center' }}
          onPress={() => router.push({ pathname: '/login', params: { fromStory: id } })}>
          <Text style={{ color: tc(purple) }}>Đăng nhập để bình luận</Text>
        </Pressable>
      ))}
      {loading ? <Text style={{ color: tc('#85627c') }}>Đang tải bình luận…</Text>
        : error ? <Pressable accessibilityRole="button" onPress={reload} style={{ minHeight: 48, justifyContent: 'center' }}>
          <Text style={{ color: tc(purple) }}>Tải lại bình luận</Text>
        </Pressable>
        : !comments.length ? <Text style={{ color: tc('#85627c') }}>Chưa có bình luận nào.</Text>
        : comments.slice(0, expanded ? comments.length : 1).map(c => (
          <CommentItem key={c.id} comment={c} storyId={id} deleting={deleting === c.id} onDelete={confirmDelete}
            onReport={(item) => setReporting({ type: 'COMMENT', id: item.id, label: '“' + item.content + '”' })} />
        ))}
      {expanded && !loading && !error && comments.length > 1 && (
        <View style={[row, { justifyContent: 'center', gap: 12 }]}>
          {!pages.done && (
            <Pressable accessibilityRole="button" accessibilityState={{ busy }} disabled={busy} onPress={loadMore}
              style={{ minHeight: 48, justifyContent: 'center' }}>
              <View style={[row, pill, { backgroundColor: busy ? tc('#b99ec9') : tc(purple), borderColor: busy ? tc('#b99ec9') : tc(purple) }]}>
                <Ionicons name={moreError ? 'refresh' : 'chatbubbles-outline'} size={17} color={tc('#fff')} />
                <Text style={{ color: tc('#fff'), fontWeight: '800' }}>
                  {busy ? 'Đang tải…' : moreError ? 'Thử lại' : 'Xem thêm bình luận'}
                </Text>
              </View>
            </Pressable>
          )}
          <Pressable accessibilityRole="button" accessibilityLabel="Thu gọn bình luận" accessibilityState={{ expanded }}
            onPress={() => { setExpanded(false); onCollapse?.(); }} style={{ minHeight: 48, justifyContent: 'center' }}>
            <View style={[row, pill, { borderColor: tc(purple) }]}>
              <Ionicons name="chevron-up" size={17} color={tc(purple)} />
              <Text style={{ color: tc(purple), fontWeight: '800' }}>Thu gọn</Text>
            </View>
          </Pressable>
        </View>
      )}
      {moreError ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340'), textAlign: 'center' }}>{moreError}</Text> : null}
    </View>
  );
}

function Tile({ item, width, square }) {
  return (
    <Pressable accessibilityRole="button" style={{ width, gap: 4 }} onPress={() => router.push('/story/' + item.id)}>
      <Cover story={item} style={{ aspectRatio: square ? 1 : 0.74, width: '100%' }} />
      <Text numberOfLines={2} style={{ color: tc(ink), fontWeight: '800', fontSize: 15 }}>{item.title}</Text>
      {square ? <Text numberOfLines={1} style={{ color: tc('#88577e'), fontSize: 13 }}>{item.categories[0]?.name || item.status}</Text>
        : <Text style={{ color: tc(ink), fontSize: 13 }}><Ionicons name="flame" color={tc('#ee8811')} /> {views(item.viewCount)}</Text>}
    </Pressable>
  );
}

function Recommendations({ story, width }) {
  const load = useCallback(async () => {
    const [related, popular] = await Promise.allSettled([
      getStories({ category: story.categories[0]?.id, type: story.categories.length ? undefined : story.type, size: 12 }),
      getStories({ sort: 'views', size: 20 }),
    ]);
    const seen = new Set([story.id]);
    function pick(page, limit) {
      const items = [];
      for (const item of page.value?.items || []) {
        if (seen.has(item.id)) continue;
        seen.add(item.id);
        items.push(item);
        if (items.length === limit) break;
      }
      return items;
    }
    const similar = pick(related, 5);
    return { similar, picks: pick(popular, 6) };
  }, [story]);
  const { data } = useLoad(load);
  if (!data) return null;
  return (
    <>
      {!!data.similar.length && <>
        <Text style={heading}>Tác phẩm tương tự</Text>
        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 10 }}>
          {data.similar.map(item => <Tile key={item.id} item={item} width={width * 0.29} />)}
        </ScrollView>
      </>}
      {!!data.picks.length && <>
        <LinearGradient colors={[tc('#f2ddff'), tc('#f8eaf6'), tc('#eac7fa')]} start={{x:0,y:0}} end={{x:1,y:1}}
          style={[row, { borderRadius: 18, paddingHorizontal: 12, marginHorizontal: -8 }]}>
          <Ionicons name="star" size={23} color={tc('#b76fe0')} />
          <View style={{ flex: 1, paddingVertical: 10 }}>
            <Text style={[heading, { fontSize: 22 }]}>Yomii gợi ý</Text>
            <Text style={{ color: tc(ink) }}>Truyện được đọc nhiều</Text>
          </View>
          <Image source={mascot} resizeMode="contain" style={{ width: 102, height: 72 }} />
        </LinearGradient>
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 10 }}>
          {data.picks.map(item => <Tile key={item.id} item={item} square width={Math.floor((width - 57) / 3)} />)}
        </View>
      </>}
    </>
  );
}

// GM2: điểm trung bình và chấm sao. Bấm lại đúng số sao đang chọn để bỏ đánh giá.
// Chấm sao rồi thì viết thêm cảm nhận; bên dưới là cảm nhận của người khác.
const REVIEW_PAGE = 5;

function RatingBlock({ id }) {
  const { user, getRating, rateStory, optional } = useAuth();
  const load = useCallback(() => getRating(id), [getRating, id]);
  const { data, error, reload } = useLoad(load);
  const [summary, setSummary] = useState(null);
  const [busy, setBusy] = useState(false);
  const [writing, setWriting] = useState(false);
  const [draft, setDraft] = useState('');
  const firstReviews = useCallback(() => optional(api.getReviews, id, 0, REVIEW_PAGE), [optional, id]);
  const { data: firstPage, reload: reloadReviews } = useLoad(firstReviews);
  // Các trang tải thêm gắn với trang đầu; trang đầu tải lại thì bỏ các trang thêm
  const [extra, setExtra] = useState(null);
  const reviews = extra?.base === firstPage ? extra.items : firstPage;
  const more = extra?.base === firstPage ? extra.more : (firstPage?.length === REVIEW_PAGE);
  const [reporting, setReporting] = useState(null);
  const current = summary?.base === data ? summary.value : data;

  async function loadMoreReviews() {
    try {
      const list = await optional(api.getReviews, id, Math.ceil(reviews.length / REVIEW_PAGE), REVIEW_PAGE);
      setExtra({ base: firstPage, items: [...reviews, ...list.filter((r) => !reviews.some((o) => o.id === r.id))], more: list.length === REVIEW_PAGE });
    } catch (e) {
      Alert.alert('Chưa tải được cảm nhận', e.message);
    }
  }

  async function choose(score) {
    if (!user) return router.push('/login');
    setBusy(true);
    try {
      const value = await rateStory(id, current?.mine === score ? 0 : score);
      setSummary({ base: data, value });
      if (!value.mine) {
        setWriting(false);
        reloadReviews();
      }
    } catch (e) {
      Alert.alert('Chưa lưu được đánh giá', e.message);
    } finally {
      setBusy(false);
    }
  }

  async function saveReview() {
    if (!current?.mine || busy) return;
    setBusy(true);
    try {
      const value = await rateStory(id, current.mine, draft.trim());
      setSummary({ base: data, value });
      setWriting(false);
      reloadReviews();
    } catch (e) {
      Alert.alert('Chưa lưu được cảm nhận', e.message);
    } finally {
      setBusy(false);
    }
  }

  function startWriting() {
    setDraft(current?.myReview || '');
    setWriting(true);
  }

  return (
    <View style={{ borderTopWidth: 1, borderColor: tc('#ebdbe5'), paddingTop: 15, gap: 8 }}>
      <View style={[row, { justifyContent: 'space-between' }]}>
        <Text style={heading}>Đánh giá</Text>
        {error ? <Text accessibilityRole="button" onPress={reload} style={{ color: tc(purple), padding: 10 }}>Tải lại</Text>
          : <View style={row} accessible accessibilityLabel={'Điểm trung bình: ' + ratingText(current)}>
            {starIcons(current?.average).map((icon, i) => <Ionicons key={i} name={icon} size={16} color={tc('#e3a21a')} />)}
            <Text style={{ color: tc('#85627c') }}>{current ? ratingText(current) : '…'}</Text>
          </View>}
      </View>
      <View style={[row, { justifyContent: 'center', gap: 4 }]}>
        {[1, 2, 3, 4, 5].map(score => {
          const filled = (current?.mine || 0) >= score;
          return (
            <Pressable key={score} accessibilityRole="button" disabled={busy || !current}
              accessibilityLabel={score + ' sao'} accessibilityState={{ selected: current?.mine === score, disabled: busy || !current }}
              onPress={() => choose(score)} style={{ width: 50, height: 50, ...center, opacity: busy ? 0.5 : 1 }}>
              <Ionicons name={filled ? 'star' : 'star-outline'} size={34} color={tc(filled ? '#f0a500' : '#d3b9cf')} />
            </Pressable>
          );
        })}
      </View>
      <Text style={{ textAlign: 'center', color: tc('#85627c'), fontSize: 13 }}>
        {!user ? 'Đăng nhập để chấm điểm truyện này' : current?.mine ? `Bạn chấm ${current.mine} sao · bấm lại để bỏ` : 'Chạm vào sao để chấm điểm'}
      </Text>

      {!!current?.mine && !writing && (
        <View style={{ gap: 6, alignItems: 'center' }}>
          {!!current.myReview && (
            <Text numberOfLines={3} style={{ alignSelf: 'stretch', color: tc(ink), fontStyle: 'italic', padding: 12, borderRadius: 14, backgroundColor: tc('#f5e8f3') }}>
              “{current.myReview}”
            </Text>
          )}
          <Pressable accessibilityRole="button" onPress={startWriting}
            style={[row, pill, { borderColor: tc('#dcc6ea'), justifyContent: 'center' }]}>
            <Ionicons name="create-outline" size={17} color={tc(purple)} />
            <Text style={{ color: tc(purple), fontWeight: '800' }}>{current.myReview ? 'Sửa cảm nhận' : 'Viết cảm nhận'}</Text>
          </Pressable>
        </View>
      )}

      {writing && (
        <View style={{ gap: 8 }}>
          <TextInput accessibilityLabel="Cảm nhận của bạn về truyện" placeholder="Truyện có gì hay, có gì chưa ổn? Tránh tiết lộ nội dung nhé."
            placeholderTextColor={tc('#85627c')} value={draft} onChangeText={setDraft} maxLength={1000} multiline editable={!busy}
            style={{ minHeight: 96, padding: 12, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'),
              backgroundColor: tc('#fff'), color: tc(ink), textAlignVertical: 'top' }} />
          <View style={[row, { justifyContent: 'space-between' }]}>
            <Text style={{ color: tc('#85627c'), fontSize: 12 }}>{draft.length}/1000</Text>
            <View style={[row, { gap: 8 }]}>
              <Pressable accessibilityRole="button" onPress={() => setWriting(false)} style={{ minHeight: 40, paddingHorizontal: 14, justifyContent: 'center' }}>
                <Text style={{ color: tc('#85627c'), fontWeight: '700' }}>Hủy</Text>
              </Pressable>
              {!!current?.myReview && (
                <Pressable accessibilityRole="button" disabled={busy} onPress={() => { setDraft(''); }} style={{ minHeight: 40, paddingHorizontal: 10, justifyContent: 'center' }}>
                  <Text style={{ color: tc('#9f2340'), fontWeight: '700' }}>Xóa chữ</Text>
                </Pressable>
              )}
              <Pressable accessibilityRole="button" disabled={busy || (!draft.trim() && !current?.myReview)} onPress={saveReview}
                style={{ minHeight: 40, paddingHorizontal: 16, borderRadius: 20, justifyContent: 'center',
                  backgroundColor: busy || (!draft.trim() && !current?.myReview) ? tc('#85627c') : tc(purple) }}>
                <Text style={{ color: '#fff', fontWeight: '800' }}>{busy ? 'Đang lưu…' : 'Lưu cảm nhận'}</Text>
              </Pressable>
            </View>
          </View>
        </View>
      )}

      {!!reviews?.length && (
        <View style={{ gap: 8, marginTop: 6 }}>
          <Text style={{ fontWeight: '800', color: tc(ink) }}>Cảm nhận của bạn đọc ({current?.reviews ?? reviews.length})</Text>
          {reviews.map((r) => (
            <View key={r.id} style={{ padding: 12, borderRadius: 14, backgroundColor: tc('#faf1f8'), gap: 4 }}>
              <View style={[row, { gap: 8 }]}>
                {r.avatar ? <Image source={{ uri: r.avatar }} style={{ width: 28, height: 28, borderRadius: 14 }} />
                  : <Ionicons name="person-circle" size={28} color={tc('#b577bf')} />}
                <Text numberOfLines={1} style={{ flexShrink: 1, fontWeight: '800', color: tc('#791075') }}>{r.name}</Text>
                <View style={row} accessible accessibilityLabel={r.score + ' sao'}>
                  {[1, 2, 3, 4, 5].map((n) => <Ionicons key={n} name={n <= r.score ? 'star' : 'star-outline'} size={12} color={tc('#e3a21a')} />)}
                </View>
                <View style={{ flex: 1 }} />
                {!r.mine && (
                  <Pressable accessibilityRole="button" accessibilityLabel={'Báo cáo cảm nhận của ' + r.name} hitSlop={6}
                    onPress={() => (user ? setReporting({ type: 'REVIEW', id: r.id, label: '“' + r.content + '”' }) : router.push('/login'))}
                    style={{ width: 32, height: 32, ...center }}>
                    <Ionicons name="flag-outline" size={16} color={tc('#a0869b')} />
                  </Pressable>
                )}
              </View>
              <Text style={{ color: tc(ink), lineHeight: 21 }}>{r.content}</Text>
              {timeAgo(r.updatedAt) ? <Text style={{ color: tc('#85627c'), fontSize: 12 }}>{timeAgo(r.updatedAt)}</Text> : null}
            </View>
          ))}
          {more && (
            <Pressable accessibilityRole="button" onPress={loadMoreReviews}
              style={{ alignSelf: 'center', minHeight: 40, justifyContent: 'center', paddingHorizontal: 12 }}>
              <Text style={{ color: tc(purple), fontWeight: '800' }}>Xem thêm cảm nhận</Text>
            </Pressable>
          )}
        </View>
      )}
      <ReportSheet target={reporting} onClose={() => setReporting(null)} />
    </View>
  );
}

export function Details({ story, description, width, onCollapse }) {
  const commentsY = useRef(0);
  const [expanded, setExpanded] = useState(false);
  const [long, setLong] = useState(false);
  return (
    <View style={{ padding: 18, gap: 16 }}>
      {!!story.categories.length && <View style={[row, { flexWrap: 'wrap', rowGap: 0 }]}>
        {story.categories.map((c, i) => (
          <Pressable key={c.id} accessibilityRole="button" style={{ minHeight: 48, justifyContent: 'center' }}
            onPress={() => router.push({ pathname: '/category/[id]', params: { id: c.id, name: c.name } })}>
            <View style={[row, { backgroundColor: tc('#f2e2f5'), borderRadius: 20, paddingHorizontal: 13, paddingVertical: 7 }]}>
              <Ionicons name={['heart-outline', 'school-outline', 'star-outline'][i % 3]} size={17} color={tc(ink)} />
              <Text style={{ color: tc(ink) }}>{c.name}</Text>
            </View>
          </Pressable>
        ))}
      </View>}
      {!!description && <View>
        <Text style={{ fontSize: 16, color: tc('#381132'), lineHeight: 24 }} numberOfLines={long && !expanded ? 3 : undefined}
          onTextLayout={e => { if (e.nativeEvent.lines.length > 3) setLong(true); }}>{description}</Text>
        {long && <Text accessibilityRole="button" onPress={() => setExpanded(!expanded)} style={{ fontWeight: '800', color: tc(purple), paddingVertical: 15 }}>
          {expanded ? 'Thu gọn ⌃' : 'Xem thêm ﹀'}
        </Text>}
      </View>}
      <RatingBlock id={story.id} />
      <View onLayout={e => { commentsY.current = e.nativeEvent.layout.y; }}>
        <Comments id={story.id} onCollapse={() => onCollapse?.(commentsY.current)} />
      </View>
      <Recommendations story={story} width={width} />
    </View>
  );
}
