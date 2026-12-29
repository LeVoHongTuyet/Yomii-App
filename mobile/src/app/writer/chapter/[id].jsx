import { Ionicons } from '@expo/vector-icons';
import { Stack, useLocalSearchParams } from 'expo-router';
import { useCallback, useRef, useState } from 'react';
import { ActivityIndicator, Alert, KeyboardAvoidingView, Platform, Pressable, ScrollView, TextInput, View } from 'react-native';
import Status from '../../../components/Status';
import Text from '../../../components/ThemedText';
import ComicPages, { pickPages, shrinkPage } from '../../../components/ComicPages';
import SchedulePicker from '../../../components/SchedulePicker';
import Badge from '../../../components/WriterBadge';
import * as api from '../../../data/api';
import { useAuth } from '../../../hooks/useAuth';
import { useConfirmLeave } from '../../../hooks/useConfirmLeave';
import { useLoad } from '../../../hooks/useLoad';
import { c as tc } from '../../../hooks/useTheme';
import { contentLength, MAX_CHAPTER_CHARS, MIN_SUBMIT_CHARS, wordCount } from '../../../services/writer';

const ink = '#3f0b52';
const purple = '#8200d9';
const ISSUE = { spelling: 'Chính tả', repeat: 'Lặp', mismatch: 'Nhầm chương', short: 'Quá ngắn', other: 'Khác' };

function Action({ label, icon, onPress, busy, disabled, primary, danger }) {
  const off = disabled || busy;
  const fg = primary ? '#fff' : danger ? tc('#9f2340') : tc(purple);
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={label} disabled={off} onPress={onPress}
      style={{ minHeight: 48, paddingHorizontal: 16, borderRadius: 24, flexDirection: 'row', gap: 6, alignItems: 'center', justifyContent: 'center',
        backgroundColor: primary ? (off ? tc('#c9b3d6') : tc(purple)) : tc('#fff'), borderWidth: primary ? 0 : 1,
        borderColor: danger ? tc('#f1b8c6') : tc('#dcc6ea'), opacity: off && !primary ? 0.5 : 1 }}>
      {busy ? <ActivityIndicator color={primary ? '#fff' : tc(purple)} /> : <Ionicons name={icon} size={18} color={fg} />}
      <Text style={{ color: fg, fontWeight: '900' }}>{label}</Text>
    </Pressable>
  );
}

function Editor({ chapter, storyId, storyApproved, comic }) {
  const { authed } = useAuth();
  const [saved, setSaved] = useState(chapter);
  const [title, setTitle] = useState(chapter?.title || '');
  const [content, setContent] = useState(chapter?.content || '');
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [check, setCheck] = useState(null);
  const review = saved?.review || 'DRAFT';
  const pending = review === 'PENDING';
  const length = contentLength(content);
  // Truyện tranh: nội dung là trang ảnh (lưu ngay khi tải), chỉ tên chương là phần cần lưu
  const dirty = !saved || title !== (saved.title || '') || (!comic && content !== (saved.content || ''));
  const hasText = !!(title.trim() || (!comic && content.trim()));
  const pageList = saved?.pages || [];
  const canSubmit = comic ? pageList.length >= 1 : length >= MIN_SUBMIT_CHARS;
  const scroller = useRef(null);
  // Thoát khi chương còn chỗ chưa lưu thì hỏi lại, tránh mất bài đang viết
  const leave = useConfirmLeave(dirty && (!!saved || hasText), 'Chưa lưu chương', 'Thoát bây giờ sẽ mất phần vừa viết.');

  async function run(name, fn) {
    setBusy(name);
    setError('');
    setMessage('');
    try {
      await fn();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy('');
    }
  }

  async function persist() {
    const form = comic ? { title: title.trim() } : { title: title.trim(), content };
    const result = saved
      ? await authed(api.updateWriterChapter, saved.id, form)
      : await authed(api.createWriterChapter, storyId, form);
    setSaved(result);
    setTitle(result.title || '');
    return result;
  }

  function save() {
    const go = () => run('save', async () => { await persist(); setMessage('Đã lưu bản nháp.'); });
    if (review === 'APPROVED') {
      Alert.alert('Sửa chương đã đăng?', 'Chương sẽ tạm ẩn với người đọc cho tới khi được duyệt lại.', [
        { text: 'Hủy', style: 'cancel' }, { text: 'Lưu', onPress: go },
      ]);
    } else go();
  }

  const aiCheck = () => run('check', async () => {
    const target = dirty ? await persist() : saved;
    setCheck(await authed(api.checkWriterChapter, target.id, content));
    setTimeout(() => scroller.current?.scrollToEnd({ animated: true }), 100);
  });

  function submit() {
    Alert.alert('Gửi duyệt chương?', 'Trong lúc chờ duyệt bạn chưa sửa được chương này.', [
      { text: 'Để sau', style: 'cancel' },
      { text: 'Gửi duyệt', onPress: () => run('submit', async () => {
        const target = dirty ? await persist() : saved;
        setSaved(await authed(api.submitWriterChapter, target.id));
        setMessage('Đã gửi duyệt. Bạn sẽ nhận thông báo khi có kết quả.');
      }) },
    ]);
  }

  // Sửa trang của chương đã đăng thì chương tạm ẩn chờ duyệt lại: hỏi trước
  function confirmEdit(go) {
    if (review !== 'APPROVED') return go();
    Alert.alert('Sửa chương đã đăng?', 'Chương sẽ tạm ẩn với người đọc cho tới khi được duyệt lại.', [
      { text: 'Hủy', style: 'cancel' }, { text: 'Tiếp tục', onPress: go },
    ]);
  }

  function addPages() {
    confirmEdit(async () => {
      const assets = await pickPages(200 - pageList.length);
      if (!assets.length) return;
      await run('pages', async () => {
        const target = saved && !dirty ? saved : await persist();
        const small = [];
        for (const asset of assets) small.push(await shrinkPage(asset));
        setSaved(await authed(api.uploadWriterPages, target.id, small));
        setMessage(`Đã thêm ${small.length} trang.`);
      });
    });
  }

  function movePage(page, direction) {
    confirmEdit(() => run('move', async () => setSaved(await authed(api.moveWriterPage, page.id, direction))));
  }

  function deletePage(page) {
    Alert.alert(`Xóa trang ${page.number}?`, undefined, [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: () => confirmEdit(() => run('page', async () => setSaved(await authed(api.deleteWriterPage, page.id)))) },
    ]);
  }

  function remove() {
    Alert.alert('Xóa chương?', 'Chương nháp này sẽ bị xóa.', [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: () => run('delete', async () => {
        await authed(api.deleteWriterChapter, saved.id);
        leave();
      }) },
    ]);
  }

  return (
    <KeyboardAvoidingView style={{ flex: 1 }} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
      <Stack.Screen options={{ title: saved ? `Chương ${saved.number}` : 'Chương mới' }} />
      <ScrollView ref={scroller} contentContainerStyle={{ padding: 16, gap: 12, paddingBottom: 48 }} keyboardShouldPersistTaps="handled">
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
          <Badge review={saved?.scheduled ? 'SCHEDULED' : review} />
          {saved?.storyTitle ? <Text numberOfLines={1} style={{ flex: 1, color: tc('#6b6472') }}>{saved.storyTitle}</Text> : null}
        </View>
        {saved?.reviewNote ? <Text style={{ color: tc('#9f2340') }}>Lý do trả lại: {saved.reviewNote}</Text> : null}
        {pending ? <Text style={{ color: tc('#6b6472') }}>Chương đang chờ duyệt, chưa sửa được.</Text> : null}

        <TextInput value={title} onChangeText={setTitle} maxLength={200} editable={!pending} accessibilityLabel="Tên chương"
          spellCheck={false} autoCorrect={false}
          placeholder={saved ? `Chương ${saved.number}` : 'Tên chương'} placeholderTextColor={tc('#a0869b')}
          style={{ minHeight: 48, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), paddingHorizontal: 12, color: tc(ink),
            fontSize: 17, fontWeight: '800', backgroundColor: tc('#fff') }} />
        {comic ? (
          <ComicPages pages={pageList} busy={busy} locked={pending} onAdd={addPages} onMove={movePage} onDelete={deletePage} />
        ) : (<>
        <TextInput value={content} onChangeText={setContent} maxLength={MAX_CHAPTER_CHARS} multiline editable={!pending}
          spellCheck={false} autoCorrect={false}
          accessibilityLabel="Nội dung chương" placeholder="Viết nội dung chương ở đây..." placeholderTextColor={tc('#a0869b')}
          style={{ minHeight: 360, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), padding: 12, color: tc(ink),
            fontSize: 16, lineHeight: 26, textAlignVertical: 'top', backgroundColor: tc('#fff') }} />
        <Text style={{ fontSize: 13, color: length < MIN_SUBMIT_CHARS ? tc('#9a5b00') : tc('#85627c') }}>
          {length.toLocaleString('vi-VN')} ký tự · {wordCount(content).toLocaleString('vi-VN')} chữ
          {length < MIN_SUBMIT_CHARS ? ` · cần ít nhất ${MIN_SUBMIT_CHARS} ký tự để gửi duyệt` : ''}
        </Text>
        </>)}

        {error ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{error}</Text> : null}
        {message ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#13805f') }}>{message}</Text> : null}

        {!pending ? (
          <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
            <Action primary label="Lưu nháp" icon="save-outline" onPress={save} busy={busy === 'save'} disabled={!!busy || !dirty} />
            {!comic ? <Action label="AI kiểm tra" icon="sparkles-outline" onPress={aiCheck} busy={busy === 'check'} disabled={!!busy || length === 0} /> : null}
            {storyApproved && review !== 'APPROVED' ? (
              <Action label="Gửi duyệt" icon="paper-plane-outline" onPress={submit} busy={busy === 'submit'} disabled={!!busy || !canSubmit} />
            ) : null}
            {saved && !saved.published && review !== 'APPROVED' ? (
              <Action danger label="Xóa" icon="trash-outline" onPress={remove} busy={busy === 'delete'} disabled={!!busy} />
            ) : null}
          </View>
        ) : null}
        {saved && !saved.published ? (
          <SchedulePicker value={saved.publishAt} scheduled={saved.scheduled} disabled={!!busy}
            onSave={async (at) => {
              const result = await authed(api.scheduleWriterChapter, saved.id, at);
              setSaved(result);
              setMessage(result.published ? 'Đã bỏ hẹn, chương đã đăng.' : at ? 'Đã lưu giờ hẹn đăng.' : 'Đã bỏ hẹn giờ.');
            }} />
        ) : null}
        {!storyApproved && !pending ? (
          <Text style={{ fontSize: 13, color: tc('#6b6472') }}>Truyện chưa được duyệt: lưu nháp ở đây, rồi gửi duyệt cả truyện ở trang truyện.</Text>
        ) : null}

        {check ? (
          <View accessibilityLiveRegion="polite" style={{ gap: 8, padding: 14, borderRadius: 14, backgroundColor: tc('#f6effa') }}>
            <Text style={{ fontWeight: '800', color: tc(ink) }}>{check.summary}</Text>
            {check.issues.map((issue, i) => (
              <View key={i} style={{ gap: 2 }}>
                <Text style={{ color: tc(ink) }}><Text style={{ fontWeight: '900', color: tc(purple) }}>{ISSUE[issue.type] || issue.type}: </Text>{issue.text}</Text>
                {issue.suggestion ? <Text style={{ color: tc('#6b6472') }}>→ {issue.suggestion}</Text> : null}
              </View>
            ))}
          </View>
        ) : null}
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

// Soạn chương: id = 'new' (kèm storyId) để viết chương mới
export default function WriterChapter() {
  const { id, storyId } = useLocalSearchParams();
  const { authed } = useAuth();
  const isNew = id === 'new';
  const load = useCallback(async () => {
    const chapter = isNew ? null : await authed(api.getWriterChapter, id);
    const story = await authed(api.getWriterStory, isNew ? storyId : chapter.storyId);
    return { chapter, story };
  }, [authed, id, isNew, storyId]);
  const { data, error, loading, reload } = useLoad(load);

  if (!data) return (<><Stack.Screen options={{ title: 'Chương' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);
  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Editor chapter={data.chapter} storyId={data.story.id} storyApproved={data.story.review === 'APPROVED'}
        comic={data.story.type === 'COMIC'} />
    </View>
  );
}
