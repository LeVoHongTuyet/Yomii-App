import { downloadLabel } from '../services/downloads';
import { Ionicons } from '@expo/vector-icons';
import { router, Stack } from 'expo-router';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { FlatList, KeyboardAvoidingView, Modal, Pressable, Text, TextInput, View, useColorScheme, useWindowDimensions } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { getChapters, getStory } from '../data/api';
import { useLoad } from '../hooks/useLoad';
import { useHistoryKey } from '../hooks/useHistory';
import { useReadChapters } from '../hooks/useReadChapters';
import { findChapters } from '../services/readChapters';
import { useNarration, loadMarked, loadReader, syncBookmarks } from '../hooks/useNarration';
import { useAuth } from '../hooks/useAuth';
import { sentences } from '../services/narration';
import { listenEntry, listenKey, remainingMinutes, shouldAutoNext } from '../services/listening';
import Status from './Status';
import ChapterComments from './ChapterComments';
import AudioPanel, { Action, speed } from './reader/AudioPanel';
import ReaderContent from './reader/ReaderContent';
import ReaderSettings from './reader/ReaderSettings';
import ReaderAssistant from './reader/ReaderAssistant';
import { resolveTheme } from '../services/readerPrefs';

const light = { paper: '#fff9f5', text: '#30152f', ink: '#480939', accent: '#8200d9',
  tint: '#eedbff', sheet: '#fbebff', track: '#dfbdea', line: '#e3d4dc' };
const sepia = { paper: '#f3e5c8', text: '#3b2814', ink: '#4a2a10', accent: '#8a2fc4',
  tint: '#e9d2f2', sheet: '#f8ecd6', track: '#d9c29b', line: '#dcc8a2' };
const dark = { paper: '#201925', text: '#f9eafa', ink: '#fceaff', accent: '#d39aff',
  tint: '#563665', sheet: '#302337', track: '#76568a', line: '#543c5f' };
const row = { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' };
const titles = { chapters: 'Mục lục', voice: 'Giọng đọc', rate: 'Tốc độ đọc', timer: 'Hẹn giờ tắt', font: 'Cài đặt đọc', mark: 'Dấu trang' };

function Options({ menu, dismiss, theme, choices, bottom, header, children }) {
  return (
    <Modal visible={!!menu} transparent animationType="slide" onRequestClose={dismiss}>
      <KeyboardAvoidingView behavior="padding" style={{ flex: 1, justifyContent: 'flex-end', backgroundColor: '#16042055' }}>
        <Pressable accessibilityRole="button" accessibilityLabel="Đóng" style={{ flex: 1 }} onPress={dismiss} />
        <View style={{ backgroundColor: theme.paper, borderTopLeftRadius: 28, borderTopRightRadius: 28,
          paddingHorizontal: 22, paddingBottom: bottom + 12, maxHeight: '75%' }}>
          <View style={[row, { marginVertical: 8 }]}>
            <Text style={{ color: theme.ink, fontWeight: '800', fontSize: 20 }}>{titles[menu]}</Text>
            <Action name="close" label="Đóng" color={theme.ink} onPress={dismiss} />
          </View>
          {header}
          {children || <FlatList data={choices} keyExtractor={(_, i) => String(i)}
            keyboardShouldPersistTaps="handled"
            ListEmptyComponent={header ? <Text style={{ color: theme.ink, opacity: 0.7, paddingVertical: 16 }}>Không tìm thấy chương.</Text> : null}
            renderItem={({ item: [label, active, choose, flagged, done] }) => (
              <Pressable accessibilityRole="button" accessibilityState={{ selected: !!active }} onPress={() => { dismiss(); choose(); }}
                accessibilityLabel={label + (done && !active ? ', đã đọc' : '') + (flagged ? ', đã đánh dấu' : '')}
                style={[row, { minHeight: 49, borderTopWidth: 1, borderColor: theme.line }]}>
                <Text style={{ flex: 1, color: active ? theme.accent : theme.ink, opacity: done && !active ? 0.55 : 1, fontSize: 16 }}>{label}</Text>
                {done && !active && <Ionicons name="checkmark-done" size={20} color={theme.ink} style={{ opacity: 0.55, marginRight: 6 }} />}
                {flagged && <Ionicons name="bookmark" size={20} color={theme.accent} style={{ marginRight: 6 }} />}
                {active && <Ionicons name="checkmark" size={22} color={theme.accent} />}
              </Pressable>
            )} />}
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

// autoplay (GM26): 'next' = vừa nghe xong chương trước, đọc từ đầu; 'resume' = nghe tiếp chỗ cũ.
// sleep/until: hẹn giờ tắt mang từ chương trước sang.
function Reader({ initial, chapter, scrollProps, go, autoplay, sleep, until }) {
  const rows = useMemo(() => sentences(chapter.content), [chapter.content]);
  const { state, session, player, voices, canListen } = useNarration(rows, initial);
  const { top, bottom } = useSafeAreaInsets();
  const [menu, setMenu] = useState(null);
  // GM20: bảng bình luận của chương
  const [talk, setTalk] = useState(false);
  // AI2/AI4/AI5: trợ lý AI; nhấn giữ một câu thì mở sẵn thẻ giải nghĩa với câu đó
  const [assist, setAssist] = useState(null);
  const { authed } = useAuth();
  // GM17: đổi dấu trang thì đẩy lên server (đợi lưu trên máy xong)
  const syncMarks = () => setTimeout(() => syncBookmarks(initial.userId, authed), 300);
  const [open, setOpen] = useState(!!autoplay);
  const [scrolled, setScrolled] = useState(false);
  const { height } = useWindowDimensions();
  const [compact, collapse] = useState(height < 600);
  const [marked, setMarked] = useState(session.marked);
  const [note, setNote] = useState(session.note || '');
  const [toast, setToast] = useState(null);
  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(null), 2000);
    return () => clearTimeout(timer);
  }, [toast]);
  const [prefs, setPrefs] = useState({ size: session.size, spacing: session.spacing, theme: session.theme });
  const { size, spacing } = prefs;
  const system = useColorScheme();
  const theme = { light, sepia, dark }[resolveTheme(prefs.theme, system)];
  const customize = (changes) => {
    session.customize(changes);
    setPrefs(previous => ({ ...previous, ...changes }));
  };
  const title = useLoad(useCallback(() => getStory(chapter.storyId), [chapter.storyId]));
  const list = useLoad(useCallback(() => getChapters(chapter.storyId), [chapter.storyId]));
  const saved = useLoad(useCallback(() => loadMarked(initial.userId, chapter.storyId), [initial.userId, chapter.storyId]));
  const readIds = useReadChapters(useHistoryKey(), chapter.storyId);
  const [query, setQuery] = useState('');
  const searchable = (list.data?.length || 0) >= 8;

  function close() {
    player.close();
    session.save();
    setOpen(false);
  }
  function change(id, params) {
    if (!id || id === chapter.id) return;
    close();
    go(id, params);
  }
  // GM26: tự phát khi mở từ "Tiếp tục nghe" hoặc từ chương trước vừa nghe xong
  const started = useRef(false);
  useEffect(() => {
    if (!autoplay || started.current || !voices) return;
    started.current = true;
    if (!canListen(() => setMenu('voice'))) return;
    if (autoplay === 'next') player.jump(0, true);
    else player.toggle();
    if (Number(sleep) > 0 && remainingMinutes(until) > 0) player.timer(Number(sleep), Number(until));
  }, [autoplay, voices, canListen, player, sleep, until]);
  // Nghe hết chương thì sang chương sau, giữ hẹn giờ tắt đang chạy
  const advanced = useRef(false);
  useEffect(() => {
    if (advanced.current || !shouldAutoNext(state, chapter)) return;
    const carry = state.stopAt > 0 && remainingMinutes(state.until) > 0 ? { sleep: state.stopAt, until: state.until } : {};
    // Chạy lại effect thì hẹn lại; chỉ đánh dấu đã chuyển khi thật sự chuyển
    const timer = setTimeout(() => {
      advanced.current = true;
      player.close();
      session.save();
      go(chapter.nextChapterId, { listen: 'next', ...carry });
    }, 900);
    return () => clearTimeout(timer);
  }, [state, chapter, player, session, go]);
  // Ghi chương đang nghe để trang chủ hiện "Tiếp tục nghe"
  const heard = useRef(false);
  const storyTitle = title.data?.story?.title;
  useEffect(() => {
    if (state.playing) heard.current = true;
    if (!heard.current) return;
    const entry = listenEntry({ chapter, storyTitle, rows, state });
    AsyncStorage.setItem(listenKey(initial.userId), JSON.stringify(entry)).catch(() => {});
  }, [state.playing, state.index, state.ended, storyTitle, chapter, rows, initial.userId]); // eslint-disable-line react-hooks/exhaustive-deps
  const listen = useCallback(index => {
    if (!canListen(() => setMenu('voice'))) return;
    player.jump(index, true);
  }, [canListen, player]);
  const explain = useCallback(index => {
    const around = rows.slice(Math.max(0, index - 1), index + 2).map(r => r.text).join(' ');
    setAssist({ tab: 'explain', sentence: rows[index]?.text || '', context: around, id: Date.now() });
  }, [rows]);
  function toggle() {
    if (!canListen(() => setMenu('voice'))) return;
    setOpen(true);
    player.toggle();
  }

  function choices() {
    switch (menu) {
      case 'voice':
        return (voices || []).map(v => [v.name + ' · ' + v.language, v.identifier === state.voice?.identifier,
          () => player.configure({ voice: v })]);
      case 'rate':
        return [0.5, 0.75, 1, 1.25, 1.5, 1.75, 2].map(rate =>
          [speed(rate), rate === state.rate, () => player.configure({ rate })]);
      case 'timer':
        return [5, 10, 15, 30, 60, -1, null].map(n => [
          n === -1 ? 'Hết chương hiện tại' : n ? n + ' phút' : 'Hủy hẹn giờ', state.timer === n, () => player.timer(n)]);
      case 'chapters':
        if (!list.data) return [[list.loading ? 'Đang tải…' : 'Tải lại mục lục', false, list.reload]];
        return (searchable ? findChapters(list.data, query) : list.data).map(c => ['Chương ' + c.number + (c.title ? ' · ' + c.title : ''),
          c.id === chapter.id, () => change(c.id),
          c.id === chapter.id ? marked : !!saved.data?.has(String(c.id)), readIds.has(String(c.id))]);
      default: return [];
    }
  }

  return (
    <View style={{ flex: 1, paddingTop: top, backgroundColor: theme.paper }}>
      <Stack.Screen options={{ statusBarStyle: theme === dark ? 'light' : 'dark' }} />
      <View style={[row, { marginHorizontal: 10, borderBottomWidth: 1, borderColor: theme.line }]}>
        <Action name="chevron-back" color={theme.ink} label="Quay lại" onPress={() => {
          close();
          if (router.canGoBack()) router.back();
          else router.replace('/story/' + chapter.storyId);
        }} />
        <Text style={{ flex: 1, color: theme.ink, fontWeight: '800', fontSize: 16 }} numberOfLines={1}>
          {title.data?.story.title || chapter.title || 'Chương ' + chapter.number}
        </Text>
        {!open && scrolled && !!rows.length && <Action name="headset-outline" label="Nghe tiếp" color={theme.accent} onPress={toggle} />}
        {!!rows.length && <Action name="sparkles-outline" label="Trợ lý AI" color={theme.accent} onPress={() => setAssist({ tab: 'ask', id: Date.now() })} />}
        <Action name={marked ? 'bookmark' : 'bookmark-outline'} label={marked ? 'Bỏ đánh dấu' : 'Đánh dấu chương'}
          color={marked ? theme.accent : theme.ink} onPress={() => { setNote(session.note || ''); setMenu('mark'); }} />
        <Pressable accessibilityRole="button" onPress={() => setMenu('font')} accessibilityLabel="Cài đặt đọc"
          style={{ minWidth: 48, minHeight: 48, alignItems: 'center', justifyContent: 'center' }}>
          <Text style={{ color: theme.ink, fontWeight: '700', fontSize: 20 }}>Aa</Text>
        </Pressable>
      </View>
      <ReaderContent {...{ chapter, session, rows, theme, size, spacing, scrollProps, listen, toggle, open, setScrolled, explain }} />
      {open ? <AudioPanel {...{ theme, state, player, rows, bottom, compact, collapse, toggle, close }} menu={setMenu} />
        : <View style={[row, { paddingHorizontal: 16, paddingBottom: Math.max(bottom, 8),
          paddingTop: 5, borderTopWidth: 1, borderColor: theme.line }]}>
          {[[chapter.previousChapterId, '‹ Trước'], ['list', 'Mục lục'], ['comments', 'Bình luận'], [chapter.nextChapterId, 'Sau ›']].map(([id, label]) => (
            <Pressable key={label} accessibilityRole="button" disabled={!id}
              accessibilityLabel={id === 'comments' ? 'Bình luận chương' : label === '‹ Trước' ? 'Chương trước' : label === 'Sau ›' ? 'Chương sau' : label}
              style={{ minHeight: 48, justifyContent: 'center', opacity: id ? 1 : 0.35 }}
              onPress={() => id === 'list' ? setMenu('chapters') : id === 'comments' ? setTalk(true) : change(id)}>
              <Text style={{ fontSize: 14, fontWeight: '700', color: theme.accent }}>{label}</Text>
            </Pressable>
          ))}
        </View>}
      {!!toast && <View pointerEvents="none" accessibilityLiveRegion="polite"
        style={{ position: 'absolute', left: 0, right: 0, bottom: Math.max(bottom, 8) + 72, alignItems: 'center' }}>
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, paddingHorizontal: 18, paddingVertical: 10,
          borderRadius: 22, backgroundColor: theme.ink, elevation: 4 }}>
          <Ionicons name={toast.icon} size={18} color={theme.paper} />
          <Text style={{ color: theme.paper, fontWeight: '700', fontSize: 15 }}>{toast.text}</Text>
        </View>
      </View>}
      <ReaderAssistant visible={!!assist} start={assist} onClose={() => setAssist(null)} {...{ chapter, theme, bottom }} />
      {chapter.storyId ? <ChapterComments chapter={chapter} visible={talk} onClose={() => setTalk(false)} /> : null}
      <Options {...{ menu, theme, bottom }} dismiss={() => { setMenu(null); setQuery(''); }} choices={choices()}
        header={menu === 'chapters' && searchable ? (
          <View style={[row, { gap: 8, marginBottom: 8, paddingHorizontal: 14, borderRadius: 14, backgroundColor: theme.sheet }]}>
            <Ionicons name="search" size={18} color={theme.ink} style={{ opacity: 0.6 }} />
            <TextInput value={query} onChangeText={setQuery} placeholder="Tìm chương theo số hoặc tên"
              placeholderTextColor={theme.track} accessibilityLabel="Tìm chương" returnKeyType="search"
              style={{ flex: 1, minHeight: 46, color: theme.ink, fontSize: 16 }} />
            {!!query && <Action name="close-circle" label="Xóa ô tìm" color={theme.ink} onPress={() => setQuery('')} />}
          </View>
        ) : null}>
        {menu === 'font' ? <View style={{ paddingTop: 4, paddingBottom: 8 }}>
          <ReaderSettings prefs={prefs} onChange={customize} colors={theme} />
        </View> : menu === 'mark' ? <View style={{ gap: 12, paddingBottom: 8 }}>
          <Text style={{ color: theme.ink, opacity: 0.75 }}>
            {marked ? 'Chương này đã có dấu trang. Sửa ghi chú hoặc bỏ dấu trang.' : 'Lưu vị trí đang đọc trong chương, kèm ghi chú nếu muốn.'}
          </Text>
          <TextInput value={note} onChangeText={setNote} maxLength={200} multiline
            placeholder="Ghi chú (không bắt buộc)" placeholderTextColor={theme.track} accessibilityLabel="Ghi chú dấu trang"
            style={{ minHeight: 70, borderRadius: 14, padding: 12, backgroundColor: theme.sheet, color: theme.ink, fontSize: 16, textAlignVertical: 'top' }} />
          <View style={[row, { gap: 10 }]}>
            {marked && <Pressable accessibilityRole="button" style={{ flex: 1, minHeight: 48, borderRadius: 24, borderWidth: 1.5,
              borderColor: theme.accent, alignItems: 'center', justifyContent: 'center' }} onPress={() => {
                session.customize({ marked: false, note: '', markY: null, markedAt: null, changedAt: Date.now() });
                syncMarks();
                setMarked(false); setMenu(null);
                setToast({ text: 'Đã bỏ dấu trang', icon: 'bookmark-outline' });
              }}>
              <Text style={{ color: theme.accent, fontWeight: '800' }}>Bỏ dấu trang</Text>
            </Pressable>}
            <Pressable accessibilityRole="button" style={{ flex: 1, minHeight: 48, borderRadius: 24, backgroundColor: theme.accent,
              alignItems: 'center', justifyContent: 'center' }} onPress={() => {
                session.customize({ marked: true, note: note.trim(), markY: marked && session.markY != null ? session.markY : session.y,
                  markedAt: Date.now(), changedAt: Date.now(), label: { story: title.data?.story.title || null,
                    chapter: downloadLabel(chapter) } });
                syncMarks();
                setMarked(true); setMenu(null);
                setToast({ text: marked ? 'Đã lưu ghi chú' : 'Đã thêm dấu trang', icon: 'bookmark' });
              }}>
              <Text style={{ color: theme.paper, fontWeight: '800' }}>{marked ? 'Lưu ghi chú' : 'Lưu dấu trang'}</Text>
            </Pressable>
          </View>
        </View> : null}
      </Options>
    </View>
  );
}

export default function NovelReader({ userId, chapter, jumpToMark, ...props }) {
  // props: scrollProps, go, autoplay, sleep, until
  const load = useCallback(() => loadReader(userId, chapter, jumpToMark), [userId, chapter, jumpToMark]);
  const { data, error, reload } = useLoad(load);
  if (!data) return <Status error={error} onRetry={reload} />;
  return <Reader {...props} chapter={chapter} initial={data} />;
}
