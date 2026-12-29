import { Ionicons } from '@expo/vector-icons';
import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';
import { router, Stack, useFocusEffect, useLocalSearchParams } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Alert, Image, Pressable, ScrollView, TextInput, View } from 'react-native';
import Status from '../../../components/Status';
import Text from '../../../components/ThemedText';
import Badge from '../../../components/WriterBadge';
import * as api from '../../../data/api';
import { useAuth } from '../../../hooks/useAuth';
import { useConfirmLeave } from '../../../hooks/useConfirmLeave';
import { useLoad } from '../../../hooks/useLoad';
import { c as tc } from '../../../hooks/useTheme';
import { storyTypeName } from '../../../services/storyType';
import { biggestDrop, formatPublishAt, MAX_CATEGORIES, storyProblems, toggleCategory } from '../../../services/writer';

const ink = '#3f0b52';
const purple = '#8200d9';
const input = () => ({ minHeight: 48, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), paddingHorizontal: 12,
  color: tc(ink), fontSize: 16, backgroundColor: tc('#fff') });

function Button({ label, icon, onPress, busy, disabled, kind = 'primary' }) {
  const off = disabled || busy;
  const bg = kind === 'primary' ? (off ? '#c9b3d6' : purple) : '#ffffff';
  const fg = kind === 'primary' ? '#fff' : kind === 'danger' ? tc('#9f2340') : tc(purple);
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={label} disabled={off} onPress={onPress}
      style={{ minHeight: 48, paddingHorizontal: 16, borderRadius: 24, flexDirection: 'row', gap: 6, alignItems: 'center', justifyContent: 'center',
        backgroundColor: tc(bg), borderWidth: kind === 'primary' ? 0 : 1, borderColor: kind === 'danger' ? tc('#f1b8c6') : tc('#dcc6ea'), opacity: off && kind !== 'primary' ? 0.5 : 1 }}>
      {busy ? <ActivityIndicator color={kind === 'primary' ? '#fff' : tc(purple)} /> : icon ? <Ionicons name={icon} size={18} color={fg} /> : null}
      <Text style={{ color: fg, fontWeight: '900' }}>{label}</Text>
    </Pressable>
  );
}

// Form sửa thông tin truyện; remount theo story.id + updatedAt để lấy giá trị mới mà không cần setState trong effect
function StoryForm({ story, categories, chapters, onChanged }) {
  const { authed } = useAuth();
  const [title, setTitle] = useState(story.title || '');
  const [description, setDescription] = useState(story.description || '');
  const [status, setStatus] = useState(story.status || 'Đang cập nhật');
  const [picked, setPicked] = useState(story.categories.map((c) => c.id));
  const [busy, setBusy] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const pending = story.review === 'PENDING';
  const approved = story.review === 'APPROVED';
  const same = (a, b) => a.length === b.length && a.every((x) => b.includes(x));
  const dirty = title !== (story.title || '') || description !== (story.description || '')
    || status !== (story.status || 'Đang cập nhật') || !same(picked, story.categories.map((c) => c.id));
  // Sửa thông tin mà chưa bấm Lưu thì hỏi lại khi thoát
  const leave = useConfirmLeave(dirty && !pending, 'Chưa lưu thông tin truyện', 'Thoát bây giờ sẽ mất phần vừa sửa.');

  async function work(name, fn, done) {
    setBusy(name);
    setError('');
    setMessage('');
    try {
      await fn();
      if (done) setMessage(done);
      onChanged();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy('');
    }
  }

  const save = () => work('save', () => authed(api.updateWriterStory, story.id,
    { title: title.trim(), description: description.trim(), status, categoryIds: picked }), 'Đã lưu.');

  async function suggest() {
    setBusy('ai');
    setError('');
    setMessage('');
    try {
      const s = await authed(api.suggestWriterStory, story.id, { title: title.trim(), description });
      if (s.description) setDescription(s.description.slice(0, 255));
      if (s.categoryIds?.length) setPicked(s.categoryIds.slice(0, MAX_CATEGORIES));
      setMessage('AI đã điền mô tả' + (s.categoryNames?.length ? ' và chọn thể loại: ' + s.categoryNames.join(', ') : '') + '. Xem lại rồi bấm Lưu.');
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy('');
    }
  }

  async function pickCover() {
    const result = await ImagePicker.launchImageLibraryAsync({ mediaTypes: ['images'], allowsEditing: true, aspect: [2, 3], quality: 1 });
    if (result.canceled) return;
    const image = result.assets[0];
    await work('cover', async () => {
      const context = ImageManipulator.manipulate(image.uri);
      if (image.width > 800) context.resize({ width: 800 });
      const rendered = await context.renderAsync();
      const small = await rendered.saveAsync({ compress: 0.8, format: SaveFormat.JPEG });
      await authed(api.uploadWriterCover, story.id, { uri: small.uri });
    }, 'Đã đổi ảnh bìa.');
  }

  function submit() {
    Alert.alert('Gửi duyệt truyện?', 'Truyện và các chương đã viết sẽ được gửi cho quản trị viên. Trong lúc chờ duyệt bạn chưa sửa được.', [
      { text: 'Để sau', style: 'cancel' },
      { text: 'Gửi duyệt', onPress: () => work('submit', async () => {
        await authed(api.updateWriterStory, story.id, { title: title.trim(), description: description.trim(), status, categoryIds: picked });
        await authed(api.submitWriterStory, story.id);
      }, 'Đã gửi duyệt. Bạn sẽ nhận thông báo khi có kết quả.') },
    ]);
  }

  function remove() {
    Alert.alert('Xóa truyện?', 'Truyện và các chương chưa đăng sẽ bị xóa.', [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: async () => {
        // Không tải lại truyện vừa xóa (sẽ báo không tìm thấy), thoát luôn không hỏi
        setBusy('delete');
        setError('');
        try {
          await authed(api.deleteWriterStory, story.id);
          leave();
        } catch (e) {
          setError(e.message);
          setBusy('');
        }
      } },
    ]);
  }

  const problems = storyProblems({ ...story, description, categories: picked }, chapters);
  return (
    <View style={{ gap: 12 }}>
      <View style={{ flexDirection: 'row', gap: 14 }}>
        <Pressable accessibilityRole="button" accessibilityLabel="Đổi ảnh bìa" disabled={pending || !!busy} onPress={pickCover}
          style={{ width: 96, height: 140, borderRadius: 12, overflow: 'hidden', backgroundColor: tc('#e9d5ff'), alignItems: 'center', justifyContent: 'center' }}>
          {story.coverImage ? <Image source={{ uri: story.coverImage }} style={{ width: '100%', height: '100%' }} />
            : <View style={{ alignItems: 'center', gap: 4 }}><Ionicons name="image-outline" size={28} color={tc(purple)} /><Text style={{ fontSize: 12, color: tc(purple) }}>Thêm bìa</Text></View>}
          {busy === 'cover' ? <ActivityIndicator style={{ position: 'absolute' }} color={tc(purple)} /> : null}
        </Pressable>
        <View style={{ flex: 1, gap: 6 }}>
          <View style={{ flexDirection: 'row', gap: 6, alignItems: 'center', flexWrap: 'wrap' }}>
            <Badge review={story.review} />
            <Text style={{ fontSize: 13, fontWeight: '700', color: tc('#6b6472') }}>{storyTypeName(story.type)}</Text>
          </View>
          {story.reviewNote ? <Text style={{ color: tc('#9f2340') }}>Lý do trả lại: {story.reviewNote}</Text> : null}
          {pending ? <Text style={{ color: tc('#6b6472') }}>Đang chờ quản trị viên duyệt.</Text> : null}
          {approved ? <Text style={{ color: tc('#6b6472') }}>{story.views} lượt xem. Sửa thông tin truyện sẽ hiện ngay.</Text> : null}
        </View>
      </View>

      <Text style={{ fontWeight: '800', color: tc(ink) }}>Tên truyện</Text>
      <TextInput value={title} onChangeText={setTitle} maxLength={200} editable={!pending} accessibilityLabel="Tên truyện"
        spellCheck={false} autoCorrect={false} style={input()} />

      <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }}>
        <Text style={{ fontWeight: '800', color: tc(ink) }}>Mô tả</Text>
        <Text style={{ fontSize: 12, color: tc('#85627c') }}>{description.length}/255</Text>
      </View>
      <TextInput value={description} onChangeText={setDescription} maxLength={255} multiline editable={!pending} accessibilityLabel="Mô tả"
        spellCheck={false} autoCorrect={false}
        placeholder="Giới thiệu ngắn để người đọc muốn mở truyện" placeholderTextColor={tc('#a0869b')}
        style={[input(), { minHeight: 96, paddingTop: 12, textAlignVertical: 'top' }]} />

      <Text style={{ fontWeight: '800', color: tc(ink) }}>Thể loại (tối đa {MAX_CATEGORIES})</Text>
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
        {categories.map((c) => {
          const on = picked.includes(c.id);
          return (
            <Pressable key={c.id} accessibilityRole="checkbox" accessibilityState={{ checked: on, disabled: pending }} disabled={pending}
              onPress={() => setPicked(toggleCategory(picked, c.id))}
              style={{ minHeight: 40, paddingHorizontal: 14, borderRadius: 20, justifyContent: 'center',
                backgroundColor: on ? tc(purple) : tc('#fff'), borderWidth: 1, borderColor: on ? tc(purple) : tc('#e4cdde') }}>
              <Text style={{ color: on ? '#fff' : tc(ink), fontWeight: '700' }}>{c.name}</Text>
            </Pressable>
          );
        })}
      </View>

      <Text style={{ fontWeight: '800', color: tc(ink) }}>Trạng thái</Text>
      <View style={{ flexDirection: 'row', gap: 8 }}>
        {['Đang cập nhật', 'Hoàn thành'].map((value) => (
          <Pressable key={value} accessibilityRole="radio" accessibilityState={{ checked: status === value }} disabled={pending}
            onPress={() => setStatus(value)}
            style={{ minHeight: 40, paddingHorizontal: 14, borderRadius: 20, justifyContent: 'center',
              backgroundColor: status === value ? tc('#f3e8ff') : tc('#fff'), borderWidth: 1, borderColor: status === value ? tc(purple) : tc('#e4cdde') }}>
            <Text style={{ color: tc(ink), fontWeight: '700' }}>{value}</Text>
          </Pressable>
        ))}
      </View>

      {error ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{error}</Text> : null}
      {message ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#13805f') }}>{message}</Text> : null}
      {!pending ? (
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
          <Button label="Lưu" icon="save-outline" onPress={save} busy={busy === 'save'} disabled={!title.trim() || !!busy} />
          <Button label="AI gợi ý mô tả" icon="sparkles-outline" kind="light" onPress={suggest} busy={busy === 'ai'} disabled={!!busy || chapters.length === 0} />
        </View>
      ) : null}
      {!pending && !approved ? (
        <View style={{ gap: 8, padding: 14, borderRadius: 14, backgroundColor: tc('#f6effa') }}>
          <Text style={{ fontWeight: '800', color: tc(ink) }}>Gửi duyệt</Text>
          {problems.length ? problems.map((p) => <Text key={p} style={{ color: tc('#524959') }}>• {p}</Text>)
            : <Text style={{ color: tc('#524959') }}>Truyện đã sẵn sàng. Gửi để quản trị viên duyệt.</Text>}
          <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
            <Button label="Gửi duyệt truyện" icon="paper-plane-outline" onPress={submit} busy={busy === 'submit'} disabled={problems.length > 0 || !!busy} />
            {!story.published ? <Button label="Xóa truyện" icon="trash-outline" kind="danger" onPress={remove} busy={busy === 'delete'} disabled={!!busy} /> : null}
          </View>
        </View>
      ) : null}
    </View>
  );
}

// Sửa truyện của tôi và danh sách chương
// Thống kê theo chương: số người mở đọc, đọc xong, bình luận và % người đọc chương 1 còn theo tới chương đó
function ChapterStats({ storyId }) {
  const { authed } = useAuth();
  const load = useCallback(() => authed(api.getWriterStats, storyId), [authed, storyId]);
  const { data, error, reload } = useLoad(load);
  if (error) return <Text accessibilityRole="button" onPress={reload} style={{ color: tc(purple) }}>Chưa tải được thống kê · Thử lại</Text>;
  if (!data?.length) return null;
  const drop = biggestDrop(data);
  return (
    <View style={{ gap: 8, marginTop: 8 }}>
      <Text style={{ fontSize: 18, fontWeight: '900', color: tc(ink) }}>Thống kê theo chương</Text>
      <Text style={{ fontSize: 13, color: tc('#6b6472') }}>Đếm người đọc riêng biệt. Thanh tím là phần người đọc chương 1 còn theo tới chương đó.</Text>
      {drop ? (
        <View style={{ flexDirection: 'row', gap: 8, padding: 12, borderRadius: 14, backgroundColor: tc('#fff4e5') }}>
          <Ionicons name="trending-down" size={18} color={tc('#a15c00')} />
          <Text style={{ flex: 1, color: tc('#6b3d00') }}>
            Chương {drop.chapter.number} mất nhiều người đọc nhất ({drop.drop}% so với chương trước). Thử xem lại nhịp truyện ở chương này.
          </Text>
        </View>
      ) : null}
      {data.map((s) => (
        <View key={s.id} accessible accessibilityLabel={`Chương ${s.number}: ${s.readers} người đọc, ${s.finished} đọc xong, ${s.comments} bình luận${s.keep == null ? '' : `, giữ ${s.keep}%`}`}
          style={{ padding: 12, borderRadius: 14, backgroundColor: tc('#fff'), gap: 6 }}>
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
            <Text numberOfLines={1} style={{ flex: 1, fontWeight: '800', color: tc(ink) }}>Chương {s.number}: {s.title}</Text>
            {s.keep != null ? <Text style={{ fontWeight: '900', color: tc(purple) }}>{s.keep}%</Text> : null}
          </View>
          <View style={{ height: 6, borderRadius: 3, backgroundColor: tc('#efe4f3'), overflow: 'hidden' }}>
            <View style={{ width: `${s.keep ?? 0}%`, height: 6, backgroundColor: tc(purple) }} />
          </View>
          <Text style={{ fontSize: 12, color: tc('#85627c') }}>
            {s.readers} người đọc · {s.finished} đọc xong · {s.comments} bình luận
          </Text>
        </View>
      ))}
    </View>
  );
}

export default function WriterStory() {
  const { id } = useLocalSearchParams();
  const { authed } = useAuth();
  const load = useCallback(async () => {
    const [story, chapters, categories] = await Promise.all([
      authed(api.getWriterStory, id), authed(api.getWriterChapters, id), api.getCategories(),
    ]);
    return { story, chapters, categories };
  }, [authed, id]);
  const { data, error, loading, reload } = useLoad(load);
  useFocusEffect(useCallback(() => { reload(); }, [reload]));

  if (!data) return (<><Stack.Screen options={{ title: 'Truyện của tôi' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);
  const { story, chapters, categories } = data;
  const pending = story.review === 'PENDING';

  return (
    <ScrollView style={{ flex: 1, backgroundColor: tc('#fffcf8') }} contentContainerStyle={{ padding: 16, gap: 16, paddingBottom: 48 }}
      keyboardShouldPersistTaps="handled">
      <Stack.Screen options={{ title: story.title }} />
      <StoryForm key={story.id + ':' + story.updatedAt + ':' + story.review + ':' + story.coverImage}
        story={story} categories={categories} chapters={chapters} onChanged={reload} />

      <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 8 }}>
        <Text style={{ fontSize: 18, fontWeight: '900', color: tc(ink) }}>Chương ({chapters.length})</Text>
        {!pending ? (
          <Pressable accessibilityRole="button" accessibilityLabel="Viết chương mới"
            onPress={() => router.push({ pathname: '/writer/chapter/[id]', params: { id: 'new', storyId: story.id } })}
            style={{ minHeight: 44, paddingHorizontal: 14, borderRadius: 22, flexDirection: 'row', gap: 6, alignItems: 'center', backgroundColor: tc('#f3e8ff') }}>
            <Ionicons name="add" size={18} color={tc(purple)} />
            <Text style={{ color: tc(purple), fontWeight: '900' }}>Viết chương mới</Text>
          </Pressable>
        ) : null}
      </View>
      {chapters.length === 0 ? <Text style={{ color: tc('#85627c') }}>Chưa có chương nào.</Text> : null}
      {chapters.map((c) => (
        <Pressable key={c.id} accessibilityRole="button" accessibilityLabel={`Chương ${c.number}: ${c.title}`}
          onPress={() => router.push({ pathname: '/writer/chapter/[id]', params: { id: c.id } })}
          style={{ flexDirection: 'row', alignItems: 'center', gap: 10, padding: 12, borderRadius: 14, backgroundColor: tc('#fff') }}>
          <View style={{ flex: 1, gap: 4 }}>
            <Text numberOfLines={1} style={{ fontWeight: '800', color: tc(ink) }}>Chương {c.number}: {c.title}</Text>
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
              <Badge review={c.scheduled ? 'SCHEDULED' : c.review} />
              <Text style={{ fontSize: 12, color: tc('#85627c') }}>{story.type === 'COMIC' ? `${c.pages} trang` : `${c.length.toLocaleString('vi-VN')} ký tự`}</Text>
              {c.publishAt ? <Text style={{ fontSize: 12, color: tc('#1d4ed8'), fontWeight: '700' }}>⏰ {formatPublishAt(c.publishAt)}</Text> : null}
            </View>
            {c.reviewNote ? <Text numberOfLines={2} style={{ fontSize: 13, color: tc('#9f2340') }}>Lý do trả lại: {c.reviewNote}</Text> : null}
          </View>
          <Ionicons name="chevron-forward" size={20} color={tc('#996b96')} />
        </Pressable>
      ))}
      {story.published ? <ChapterStats storyId={story.id} /> : null}
    </ScrollView>
  );
}
