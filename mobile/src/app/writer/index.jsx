import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, FlatList, Image, Pressable, TextInput, View } from 'react-native';
import Status from '../../components/Status';
import Badge from '../../components/WriterBadge';
import Text from '../../components/ThemedText';
import * as api from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import { useLoad } from '../../hooks/useLoad';
import { c as tc } from '../../hooks/useTheme';
import { formatCoins } from '../../services/wallet';
import { storyTypeName } from '../../services/storyType';
import { reviewBadge } from '../../services/writer';
import { offerEmailVerify } from '../../services/emailVerify';

const ink = '#3f0b52';
const purple = '#8200d9';

function Register({ onDone }) {
  const { authed } = useAuth();
  const [name, setName] = useState('');
  const [agreed, setAgreed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function submit() {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      await authed(api.registerWriter, name.trim(), agreed);
      onDone();
    } catch (e) {
      offerEmailVerify(e);
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  const rules = [
    'Chỉ đăng truyện chữ do bạn viết hoặc được phép đăng.',
    'Không đăng nội dung khiêu dâm, bạo lực cực đoan, xúc phạm người khác.',
    'Truyện và chương nào cũng được kiểm duyệt trước khi hiện cho người đọc.',
    'Vi phạm nhiều lần có thể bị khóa quyền tác giả.',
  ];
  const ready = name.trim().length >= 2 && agreed && !busy;
  return (
    <View style={{ padding: 18, gap: 14 }}>
      <View style={{ alignItems: 'center', gap: 8, paddingVertical: 10 }}>
        <Ionicons name="create-outline" size={48} color={tc(purple)} />
        <Text style={{ fontSize: 22, fontWeight: '900', color: tc(ink) }}>Trở thành tác giả</Text>
        <Text style={{ textAlign: 'center', color: tc('#6b6472') }}>Viết truyện chữ của riêng bạn và chia sẻ với mọi người trên Yomii.</Text>
      </View>
      <Text style={{ fontWeight: '800', color: tc(ink) }}>Bút danh</Text>
      <TextInput value={name} onChangeText={setName} maxLength={40} accessibilityLabel="Bút danh" placeholder="Tên hiện trên truyện của bạn"
        placeholderTextColor={tc('#a0869b')}
        style={{ minHeight: 48, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), paddingHorizontal: 12, color: tc(ink),
          fontSize: 16, backgroundColor: tc('#fff') }} />
      <View style={{ gap: 6, padding: 14, borderRadius: 14, backgroundColor: tc('#f6effa') }}>
        <Text style={{ fontWeight: '800', color: tc(ink) }}>Điều khoản đăng truyện</Text>
        {rules.map((r) => <Text key={r} style={{ color: tc('#524959') }}>• {r}</Text>)}
      </View>
      <Pressable accessibilityRole="checkbox" accessibilityState={{ checked: agreed }} onPress={() => setAgreed(!agreed)}
        style={{ flexDirection: 'row', alignItems: 'center', gap: 10, minHeight: 48 }}>
        <Ionicons name={agreed ? 'checkbox' : 'square-outline'} size={26} color={tc(purple)} />
        <Text style={{ flex: 1, color: tc(ink) }}>Tôi đồng ý với điều khoản đăng truyện</Text>
      </Pressable>
      {error ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{error}</Text> : null}
      <Pressable accessibilityRole="button" disabled={!ready} onPress={submit}
        style={{ minHeight: 50, borderRadius: 25, alignItems: 'center', justifyContent: 'center', backgroundColor: ready ? tc(purple) : tc('#c9b3d6') }}>
        {busy ? <ActivityIndicator color="#fff" /> : <Text style={{ color: '#fff', fontWeight: '900', fontSize: 16 }}>Đăng ký làm tác giả</Text>}
      </Pressable>
    </View>
  );
}

function Stats({ stats }) {
  const items = [
    ['Truyện', stats.stories], ['Đã đăng', stats.published], ['Lượt xem', stats.views],
    ['Theo dõi', stats.followers], ['Bình luận', stats.comments], ['Xu bạn đọc chi', formatCoins(stats.coins)],
  ];
  return (
    <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
      {items.map(([label, value]) => (
        <View key={label} style={{ width: '31.5%', padding: 10, borderRadius: 14, backgroundColor: tc('#fff'), gap: 2 }}>
          <Text style={{ fontSize: 18, fontWeight: '900', color: tc(ink) }}>{String(value)}</Text>
          <Text style={{ fontSize: 12, color: tc('#6b6472') }}>{label}</Text>
        </View>
      ))}
    </View>
  );
}

// Xu tác giả nhận từ người đọc: tổng, 30 ngày gần đây, tỉ lệ chia và các lần nhận gần nhất
function Earnings() {
  const { authed } = useAuth();
  const load = useCallback(() => authed(api.getWriterEarnings), [authed]);
  const { data } = useLoad(load);
  const [open, setOpen] = useState(false);
  if (!data) return null;
  return (
    <View style={{ padding: 14, borderRadius: 16, backgroundColor: tc('#fff6e0'), borderWidth: 1, borderColor: tc('#f3dfae'), gap: 8 }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Ionicons name="wallet-outline" size={22} color={tc('#a15c00')} />
        <View style={{ flex: 1 }}>
          <Text style={{ fontWeight: '900', fontSize: 17, color: tc('#5c3300') }}>{formatCoins(data.total)} xu đã nhận</Text>
          <Text style={{ fontSize: 12, color: tc('#7a5520') }}>30 ngày qua: {formatCoins(data.last30Days)} xu · xu vào ví, dùng như xu thường</Text>
        </View>
      </View>
      <Text style={{ fontSize: 13, color: tc('#7a5520') }}>
        Bạn nhận {data.donatePercent}% xu khi người đọc ủng hộ truyện và {data.unlockPercent}% xu khi họ mở khóa chương đọc sớm.
      </Text>
      {data.recent.length ? (
        <Pressable accessibilityRole="button" accessibilityState={{ expanded: open }} onPress={() => setOpen(!open)} style={{ minHeight: 36, justifyContent: 'center' }}>
          <Text style={{ color: tc(purple), fontWeight: '800' }}>{open ? 'Ẩn lịch sử' : 'Xem lần nhận gần đây'}</Text>
        </Pressable>
      ) : null}
      {open ? data.recent.map((e, i) => (
        <View key={i} style={{ flexDirection: 'row', gap: 8 }}>
          <Text numberOfLines={1} style={{ flex: 1, color: tc('#5c3300') }}>{e.label}</Text>
          <Text style={{ fontWeight: '800', color: tc('#1d7a4d') }}>+{formatCoins(e.coins)}</Text>
        </View>
      )) : null}
    </View>
  );
}

// Khu tác giả: đăng ký bút danh, thống kê, danh sách truyện của tôi
export default function Writer() {
  const { user, authed } = useAuth();
  const load = useCallback(async () => {
    if (!user) return null;
    const profile = await authed(api.getWriter);
    const stories = profile.writer ? await authed(api.getWriterStories) : [];
    return { profile, stories };
  }, [user, authed]);
  const { data, error, loading, reload } = useLoad(load);
  const [title, setTitle] = useState('');
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState('');
  const [kind, setKind] = useState('NOVEL');
  useFocusEffect(useCallback(() => { reload(); }, [reload]));

  const screen = <Stack.Screen options={{ title: 'Viết truyện' }} />;
  if (!user) {
    return (
      <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', padding: 30, gap: 14, backgroundColor: tc('#fffcf8') }}>
        {screen}
        <Ionicons name="create-outline" size={48} color={tc('#b577bf')} />
        <Text style={{ textAlign: 'center', color: tc('#524959') }}>Đăng nhập để đăng truyện của riêng bạn.</Text>
        <Pressable accessibilityRole="button" onPress={() => router.push('/login')}
          style={{ minHeight: 48, paddingHorizontal: 24, borderRadius: 24, justifyContent: 'center', backgroundColor: tc(purple) }}>
          <Text style={{ color: '#fff', fontWeight: '800' }}>Đăng nhập</Text>
        </Pressable>
      </View>
    );
  }
  if (!data) return (<>{screen}<Status error={loading ? '' : error} onRetry={reload} /></>);
  if (!data.profile.writer) return (<View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>{screen}<Register onDone={reload} /></View>);

  const { profile, stories } = data;
  async function create() {
    const clean = title.trim();
    if (!clean || busy) return;
    setBusy(true);
    setFormError('');
    try {
      const made = await authed(api.createWriterStory, { title: clean, type: kind });
      setTitle('');
      router.push({ pathname: '/writer/story/[id]', params: { id: made.id } });
    } catch (e) {
      setFormError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      {screen}
      <FlatList
        data={stories}
        keyExtractor={(item) => String(item.id)}
        contentContainerStyle={{ padding: 16, gap: 10, paddingBottom: 40 }}
        ListHeaderComponent={
          <View style={{ gap: 12, paddingBottom: 6 }}>
            <Text style={{ fontSize: 20, fontWeight: '900', color: tc(ink) }}>Xin chào, {profile.penName}</Text>
            {profile.banned ? (
              <Text accessibilityRole="alert" style={{ padding: 12, borderRadius: 12, color: tc('#9f2340'), backgroundColor: tc('#fde4ea') }}>
                Quyền tác giả của bạn đang bị khóa. Bạn vẫn xem được truyện nhưng chưa đăng hay sửa được.
              </Text>
            ) : null}
            <Stats stats={profile.stats} />
            <Earnings />
            {!profile.banned ? (
              <>
                <Text style={{ fontWeight: '800', color: tc(ink), marginTop: 4 }}>Truyện mới</Text>
                <View accessibilityRole="radiogroup" style={{ flexDirection: 'row', gap: 8 }}>
                  {[['NOVEL', storyTypeName('NOVEL'), 'document-text-outline'], ['COMIC', storyTypeName('COMIC'), 'images-outline']].map(([key, label, icon]) => (
                    <Pressable key={key} accessibilityRole="radio" accessibilityState={{ checked: kind === key }} onPress={() => setKind(key)}
                      style={{ flex: 1, minHeight: 44, borderRadius: 22, flexDirection: 'row', gap: 6, alignItems: 'center', justifyContent: 'center',
                        borderWidth: 1.5, borderColor: tc(kind === key ? purple : '#e4cdde'), backgroundColor: tc(kind === key ? '#f3e8ff' : '#fff') }}>
                      <Ionicons name={icon} size={17} color={tc(kind === key ? purple : '#6b6472')} />
                      <Text style={{ fontWeight: '800', color: tc(kind === key ? purple : '#6b6472') }}>{label}</Text>
                    </Pressable>
                  ))}
                </View>
                <View style={{ flexDirection: 'row', gap: 8 }}>
                  <TextInput value={title} onChangeText={setTitle} maxLength={200} returnKeyType="done" onSubmitEditing={create}
                    accessibilityLabel="Tên truyện mới" placeholder="Tên truyện mới" spellCheck={false} autoCorrect={false} placeholderTextColor={tc('#a0869b')}
                    style={{ flex: 1, minHeight: 48, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), paddingHorizontal: 12,
                      color: tc(ink), fontSize: 16, backgroundColor: tc('#fff') }} />
                  <Pressable accessibilityRole="button" accessibilityLabel="Tạo truyện" disabled={!title.trim() || busy} onPress={create}
                    style={{ minHeight: 48, paddingHorizontal: 18, borderRadius: 14, justifyContent: 'center',
                      backgroundColor: !title.trim() || busy ? tc('#c9b3d6') : tc(purple) }}>
                    {busy ? <ActivityIndicator color="#fff" /> : <Text style={{ color: '#fff', fontWeight: '900' }}>Tạo</Text>}
                  </Pressable>
                </View>
                {formError ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{formError}</Text> : null}
              </>
            ) : null}
            <Text style={{ fontWeight: '800', color: tc(ink), marginTop: 4 }}>Truyện của tôi</Text>
          </View>
        }
        ListEmptyComponent={<Text style={{ color: tc('#85627c'), textAlign: 'center', padding: 20 }}>Bạn chưa có truyện nào. Đặt tên rồi bấm Tạo để bắt đầu.</Text>}
        renderItem={({ item }) => (
          <Pressable accessibilityRole="button" accessibilityLabel={`${item.title}, ${reviewBadge(item.review)[0]}, ${item.chapters} chương`}
            onPress={() => router.push({ pathname: '/writer/story/[id]', params: { id: item.id } })}
            style={{ flexDirection: 'row', alignItems: 'center', gap: 12, padding: 12, borderRadius: 16, backgroundColor: tc('#ffffff') }}>
            <View style={{ width: 52, height: 74, borderRadius: 8, overflow: 'hidden', backgroundColor: tc('#e9d5ff'), alignItems: 'center', justifyContent: 'center' }}>
              {item.coverImage ? <Image source={{ uri: item.coverImage }} style={{ width: '100%', height: '100%' }} />
                : <Ionicons name="book-outline" size={24} color={tc(purple)} />}
            </View>
            <View style={{ flex: 1, gap: 4 }}>
              <Text numberOfLines={1} style={{ fontSize: 17, fontWeight: '900', color: tc(ink) }}>{item.title}</Text>
              <Badge review={item.review} />
              <Text style={{ color: tc('#85627c'), fontSize: 13 }}>
                {item.type === 'COMIC' ? storyTypeName('COMIC') + ' · ' : ''}{item.chapters} chương{item.pendingChapters ? ` · ${item.pendingChapters} chờ duyệt` : ''}{item.published ? ` · ${item.views} lượt xem` : ''}
              </Text>
            </View>
            <Ionicons name="chevron-forward" size={20} color={tc('#996b96')} />
          </Pressable>
        )}
      />
    </View>
  );
}
