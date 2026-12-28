import { Stack, useLocalSearchParams } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, FlatList, KeyboardAvoidingView, Platform, Pressable, Text, View } from 'react-native';
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';

import { CommentRow, Composer, tone, useCommentActions } from '../../components/Comments';
import { useAuth } from '../../hooks/useAuth';
import { mergeComments, patchComment } from '../../services/comments';

const PAGE = 15;
const sorts = [
  { key: 'all', label: 'Tất cả' },
  { key: 'top', label: 'Nổi bật' },
  { key: 'new', label: 'Mới nhất' },
];

// Tất cả bình luận của một truyện: lọc Tất cả / Nổi bật / Mới nhất, trả lời, thích, báo cáo, xóa
export default function AllComments() {
  const { id, replyTo, replyName } = useLocalSearchParams();
  const storyId = Number(id);
  const insets = useSafeAreaInsets();
  const { getComments, getReplies } = useAuth();
  const [sort, setSort] = useState('all');
  const [list, setList] = useState({ items: [], total: 0, page: 0, hasMore: false, loading: true, more: false, error: '' });
  // Câu trả lời đã mở của từng bình luận gốc: { [id]: { open, items, loading, error } }
  const [threads, setThreads] = useState({});
  const [target, setTarget] = useState(replyTo ? { id: Number(replyTo), rootId: Number(replyTo), username: replyName } : null);
  const input = useRef(null);
  const request = useRef(0);

  const load = useCallback((page, key) => {
    const ticket = ++request.current;
    setList((s) => ({ ...s, loading: page === 0, more: page > 0, error: '' }));
    getComments(storyId, { sort: key, page, size: PAGE })
      .then((result) => {
        if (ticket !== request.current) return;
        setList((s) => ({
          items: page === 0 ? result.items : mergeComments(s.items, result.items),
          total: result.total, page, hasMore: result.hasMore, loading: false, more: false, error: '',
        }));
      })
      .catch((e) => ticket === request.current && setList((s) => ({ ...s, loading: false, more: false, error: e.message })));
  }, [getComments, storyId]);

  useEffect(() => {
    setThreads({});
    load(0, sort);
  }, [load, sort]);

  const openThread = useCallback((rootId) => {
    setThreads((t) => ({ ...t, [rootId]: { items: t[rootId]?.items ?? [], open: true, loading: true, error: '' } }));
    getReplies(rootId)
      .then((items) => setThreads((t) => ({ ...t, [rootId]: { items, open: true, loading: false, error: '' } })))
      .catch((e) => setThreads((t) => ({ ...t, [rootId]: { ...t[rootId], loading: false, error: e.message } })));
  }, [getReplies]);

  // Mở từ nút trả lời ở trang chi tiết: hiện sẵn các câu trả lời của bình luận đó
  useEffect(() => {
    if (replyTo) openThread(Number(replyTo));
  }, [replyTo, openThread]);

  const update = (commentId, change) => {
    setList((s) => ({ ...s, items: patchComment(s.items, commentId, change) }));
    setThreads((t) => Object.fromEntries(Object.entries(t).map(([k, v]) => [k, { ...v, items: patchComment(v.items, commentId, change) }])));
  };
  const removed = (c) => {
    if (c.parentId) {
      setThreads((t) => ({ ...t, [c.parentId]: { ...t[c.parentId], items: t[c.parentId].items.filter((x) => x.id !== c.id) } }));
      setList((s) => ({ ...s, total: Math.max(0, s.total - 1), items: patchComment(s.items, c.parentId, (p) => ({ replyCount: Math.max(0, p.replyCount - 1) })) }));
    } else {
      setList((s) => ({ ...s, total: Math.max(0, s.total - 1 - c.replyCount), items: s.items.filter((x) => x.id !== c.id) }));
    }
    if (target && (target.id === c.id || target.rootId === c.id)) setTarget(null);
  };
  const { toggleLike, openMenu, menu } = useCommentActions({ update, removed, storyId });

  function reply(comment) {
    const rootId = comment.parentId ?? comment.id;
    setTarget({ id: comment.id, rootId, username: comment.username });
    if (!threads[rootId]?.open && comment.replyCount) openThread(rootId);
    input.current?.focus();
  }

  function posted(comment) {
    setTarget(null);
    if (comment.parentId) {
      const rootId = comment.parentId;
      setThreads((t) => ({ ...t, [rootId]: { loading: false, error: '', ...t[rootId], open: true, items: [...(t[rootId]?.items ?? []), comment] } }));
      setList((s) => ({ ...s, total: s.total + 1, items: patchComment(s.items, rootId, (p) => ({ replyCount: p.replyCount + 1 })) }));
    } else {
      // Bình luận mới: đầu danh sách ở Mới nhất / Nổi bật, cuối danh sách (nếu đã tải hết) ở Tất cả
      setList((s) => ({
        ...s, total: s.total + 1,
        items: sort === 'all' ? (s.hasMore ? s.items : [...s.items, comment]) : [comment, ...s.items],
      }));
    }
  }

  function renderItem({ item, index }) {
    const thread = threads[item.id];
    const shown = thread?.open ? thread.items : [];
    return (
      <CommentRow comment={item} last={index === list.items.length - 1}
        onLike={() => toggleLike(item)} onReply={() => reply(item)} onMenu={() => openMenu(item)}>
        {shown.map((r) => (
          <CommentRow key={r.id} comment={r} reply onLike={() => toggleLike(r)} onReply={() => reply(r)} onMenu={() => openMenu(r)} />
        ))}
        {item.replyCount > 0 && (
          <Pressable accessibilityRole="button" accessibilityState={{ expanded: !!thread?.open }} style={{ minHeight: 34, justifyContent: 'center' }}
            onPress={() => (thread?.open
              ? setThreads((t) => ({ ...t, [item.id]: { ...t[item.id], open: false } }))
              : openThread(item.id))}>
            <Text style={{ color: tone.deep, fontWeight: '700', fontSize: 13 }}>
              {thread?.loading ? 'Đang tải…' : thread?.error ? 'Thử tải lại câu trả lời'
                : thread?.open ? 'Ẩn câu trả lời' : `── Xem ${item.replyCount} câu trả lời`}
            </Text>
          </Pressable>
        )}
      </CommentRow>
    );
  }

  return (
    <SafeAreaView edges={['bottom']} style={{ flex: 1, backgroundColor: tone.paper }}>
      <Stack.Screen options={{ title: list.loading && !list.total ? 'Bình luận' : `Bình luận (${list.total})` }} />
      <KeyboardAvoidingView style={{ flex: 1 }} behavior={Platform.OS === 'ios' ? 'padding' : undefined}
        keyboardVerticalOffset={Platform.OS === 'ios' ? insets.top + 44 : 0}>
        <FlatList
          data={list.items}
          keyExtractor={(c) => String(c.id)}
          renderItem={renderItem}
          contentContainerStyle={{ paddingHorizontal: 16, paddingBottom: 16 }}
          keyboardShouldPersistTaps="handled"
          onEndReachedThreshold={0.4}
          onEndReached={() => list.hasMore && !list.more && !list.loading && load(list.page + 1, sort)}
          ListHeaderComponent={
            <View accessibilityRole="tablist" style={{ flexDirection: 'row', gap: 8, paddingVertical: 12 }}>
              {sorts.map((s) => {
                const active = s.key === sort;
                return (
                  <Pressable key={s.key} accessibilityRole="tab" accessibilityState={{ selected: active }} onPress={() => setSort(s.key)}
                    style={{ minHeight: 34, paddingHorizontal: 15, borderRadius: 17, justifyContent: 'center',
                      backgroundColor: active ? tone.purple : tone.tint }}>
                    <Text style={{ color: active ? '#fff' : tone.deep, fontWeight: '700', fontSize: 13 }}>{s.label}</Text>
                  </Pressable>
                );
              })}
            </View>
          }
          ListEmptyComponent={
            list.loading ? <ActivityIndicator color={tone.purple} style={{ marginTop: 40 }} />
              : list.error ? (
                <Pressable accessibilityRole="button" onPress={() => load(0, sort)} style={{ padding: 30, alignItems: 'center' }}>
                  <Text style={{ color: tone.deep }}>{list.error}{'\n'}Bấm để thử lại</Text>
                </Pressable>
              ) : <Text style={{ color: tone.soft, textAlign: 'center', marginTop: 40 }}>Chưa có bình luận nào. Hãy là người đầu tiên!</Text>
          }
          ListFooterComponent={
            list.more ? <ActivityIndicator color={tone.purple} style={{ margin: 16 }} />
              : list.error && list.items.length ? (
                <Pressable accessibilityRole="button" onPress={() => load(list.page + 1, sort)} style={{ padding: 16, alignItems: 'center' }}>
                  <Text style={{ color: tone.deep }}>Không tải thêm được. Bấm để thử lại</Text>
                </Pressable>
              ) : null
          }
        />
        <View style={{ paddingHorizontal: 12, paddingTop: 8, paddingBottom: 10, borderTopWidth: 1, borderColor: tone.line, backgroundColor: tone.paper }}>
          <Composer storyId={storyId} inputRef={input} replyTo={target} onCancelReply={() => setTarget(null)} onPosted={posted} />
        </View>
      </KeyboardAvoidingView>
      {menu}
    </SafeAreaView>
  );
}
