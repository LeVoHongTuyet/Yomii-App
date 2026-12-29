import { Ionicons } from '@expo/vector-icons';
import { router, Stack, useFocusEffect, useLocalSearchParams } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Alert, FlatList, Image, Modal, Pressable, ScrollView, View } from 'react-native';
import Status from '../../components/Status';
import Text from '../../components/ThemedText';
import * as api from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import { useLoad } from '../../hooks/useLoad';
import { c as tc } from '../../hooks/useTheme';
import { deadlineText, phaseInfo, placeLabel, prizeText } from '../../services/contest';
import { offerEmailVerify } from '../../services/emailVerify';
import { storyTypeName } from '../../services/storyType';

const ink = '#3f0b52';
const purple = '#8200d9';

// Tác giả chọn truyện đã đăng để gửi dự thi
function EnterSheet({ contestId, onClose, onDone }) {
  const { authed } = useAuth();
  const load = useCallback(() => authed(api.getContestStories, contestId), [authed, contestId]);
  const { data, error, loading, reload } = useLoad(load);
  const [busy, setBusy] = useState(null);

  async function enter(story) {
    setBusy(story.storyId);
    try {
      onDone(await authed(api.enterContest, contestId, story.storyId));
    } catch (e) {
      Alert.alert('Chưa gửi được', e.message);
    } finally {
      setBusy(null);
    }
  }

  return (
    <Modal transparent animationType="slide" visible onRequestClose={onClose}>
      <Pressable accessibilityRole="button" accessibilityLabel="Đóng" onPress={onClose} style={{ flex: 1, backgroundColor: 'rgba(0,0,0,0.35)' }} />
      <View style={{ maxHeight: '75%', backgroundColor: tc('#fffcf8'), borderTopLeftRadius: 24, borderTopRightRadius: 24, padding: 18, gap: 10 }}>
        <Text accessibilityRole="header" style={{ fontWeight: '900', fontSize: 18, color: tc(ink) }}>Chọn truyện dự thi</Text>
        <Text style={{ color: tc('#6b6472'), fontSize: 13 }}>Chỉ truyện đã được duyệt và đăng mới dự thi được. Mỗi tác giả gửi tối đa 3 truyện.</Text>
        {!data ? <Status error={loading ? '' : error} onRetry={reload} /> : (
          <ScrollView contentContainerStyle={{ gap: 8, paddingBottom: 12 }}>
            {data.length === 0 ? <Text style={{ color: tc('#85627c'), padding: 12 }}>Bạn chưa có truyện nào.</Text> : null}
            {data.map((s) => {
              const disabled = !!s.problem || s.entered || busy !== null;
              return (
                <Pressable key={s.storyId} accessibilityRole="button" disabled={disabled} onPress={() => enter(s)}
                  accessibilityLabel={`${s.title}${s.entered ? ', đã dự thi' : s.problem ? ', ' + s.problem : ''}`}
                  style={{ flexDirection: 'row', gap: 10, alignItems: 'center', padding: 10, borderRadius: 14, backgroundColor: tc('#fff'), opacity: s.problem ? 0.6 : 1 }}>
                  {s.coverImage ? <Image source={{ uri: s.coverImage }} style={{ width: 40, height: 56, borderRadius: 6 }} />
                    : <View style={{ width: 40, height: 56, borderRadius: 6, backgroundColor: tc('#efe6fb') }} />}
                  <View style={{ flex: 1 }}>
                    <Text numberOfLines={1} style={{ fontWeight: '800', color: tc(ink) }}>{s.title}</Text>
                    <Text style={{ fontSize: 12, color: tc(s.entered ? '#1d7a4d' : '#9f2340') }}>{s.entered ? 'Đã dự thi' : s.problem || ''}</Text>
                  </View>
                  {busy === s.storyId ? <ActivityIndicator color={tc(purple)} />
                    : !disabled ? <Ionicons name="add-circle" size={26} color={tc(purple)} /> : null}
                </Pressable>
              );
            })}
          </ScrollView>
        )}
      </View>
    </Modal>
  );
}

export default function ContestDetail() {
  const { id } = useLocalSearchParams();
  const { user, authed, optional } = useAuth();
  const load = useCallback(() => optional(api.getContest, id), [optional, id]);
  const { data: loaded, error, loading, reload } = useLoad(load);
  const [fresh, setFresh] = useState(null);
  const [busy, setBusy] = useState(null);
  const [picking, setPicking] = useState(false);
  // Quay lại màn hình thì tải lại từ máy chủ, bỏ kết quả tạm
  useFocusEffect(useCallback(() => { setFresh(null); reload(); }, [reload]));
  // Kết quả mới nhất sau khi bình chọn/gửi bài
  const data = fresh || loaded;

  if (!data) return (<><Stack.Screen options={{ title: 'Cuộc thi' }} /><Status error={loading ? '' : error} onRetry={reload} /></>);
  const c = data.contest;
  const phase = phaseInfo(c.phase);
  const announced = c.phase === 'ANNOUNCED';

  async function act(key, fn) {
    if (!user) {
      router.push('/login');
      return;
    }
    setBusy(key);
    try {
      setFresh(await fn());
    } catch (e) {
      if (!offerEmailVerify(e)) Alert.alert('Chưa thực hiện được', e.message);
    } finally {
      setBusy(null);
    }
  }

  const vote = (entry) => act(entry.id, () => (data.myVote === entry.id
    ? authed(api.unvoteContest, c.id) : authed(api.voteContest, c.id, entry.id)));

  function withdraw(entry) {
    Alert.alert('Rút truyện khỏi cuộc thi?', 'Phiếu bình chọn cho truyện này sẽ mất.', [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Rút', style: 'destructive', onPress: () => act('w' + entry.id, () => authed(api.withdrawContestEntry, entry.id)) },
    ]);
  }

  return (
    <View style={{ flex: 1, backgroundColor: tc('#fffcf8') }}>
      <Stack.Screen options={{ title: 'Cuộc thi' }} />
      <FlatList
        data={data.entries}
        keyExtractor={(item) => String(item.id)}
        contentContainerStyle={{ padding: 16, gap: 10 }}
        ListHeaderComponent={(
          <View style={{ gap: 8, paddingBottom: 6 }}>
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
              <Text accessibilityRole="header" style={{ flex: 1, fontWeight: '900', fontSize: 22, color: tc(ink) }}>{c.title}</Text>
              <View style={{ paddingHorizontal: 10, paddingVertical: 4, borderRadius: 12, backgroundColor: tc(phase.bg) }}>
                <Text style={{ fontSize: 12, fontWeight: '800', color: tc(phase.color) }}>{phase.label}</Text>
              </View>
            </View>
            {c.theme ? <Text style={{ color: tc('#5b1fb0'), fontWeight: '700' }}>Chủ đề: {c.theme}</Text> : null}
            {prizeText(c) ? <Text style={{ color: tc('#b5650d'), fontWeight: '700' }}>🏆 {prizeText(c)}</Text> : null}
            <Text style={{ color: tc('#6b6472') }}>{deadlineText(c)}</Text>
            {c.newStoriesOnly ? <Text style={{ color: tc('#6b6472'), fontSize: 13 }}>Chỉ nhận truyện mới viết từ ngày cuộc thi mở.</Text> : null}
            {data.description ? <Text style={{ color: tc(ink), lineHeight: 21 }}>{data.description}</Text> : null}
            {data.canEnter ? (
              <Pressable accessibilityRole="button" onPress={() => setPicking(true)}
                style={{ minHeight: 46, borderRadius: 23, backgroundColor: tc(purple), flexDirection: 'row', gap: 6, alignItems: 'center', justifyContent: 'center', marginTop: 4 }}>
                <Ionicons name="paper-plane-outline" size={18} color="#fff" />
                <Text style={{ color: '#fff', fontWeight: '900' }}>Gửi truyện dự thi</Text>
              </Pressable>
            ) : null}
            {data.canVote ? (
              <Text style={{ color: tc('#6b6472'), fontSize: 13 }}>
                Mỗi người 1 phiếu, đổi được tới khi hết hạn bình chọn.{data.myVote ? '' : ' Bạn chưa bình chọn.'}
              </Text>
            ) : null}
            <Text style={{ fontWeight: '900', fontSize: 16, color: tc(ink), marginTop: 6 }}>
              {announced ? 'Kết quả' : 'Truyện dự thi'} ({data.entries.length})
            </Text>
          </View>
        )}
        ListEmptyComponent={<Text style={{ color: tc('#85627c'), textAlign: 'center', padding: 20 }}>Chưa có truyện dự thi.</Text>}
        renderItem={({ item }) => {
          const voted = data.myVote === item.id;
          return (
            <View style={{ flexDirection: 'row', gap: 12, padding: 12, borderRadius: 16, backgroundColor: tc(item.place ? '#fff8ec' : '#fff'),
              borderWidth: 1, borderColor: tc(item.place ? '#f5d7a1' : '#f0e2ea') }}>
              <Pressable accessibilityRole="link" accessibilityLabel={`Mở truyện ${item.title}`} onPress={() => router.push('/story/' + item.storyId)}>
                {item.coverImage ? <Image source={{ uri: item.coverImage }} style={{ width: 58, height: 82, borderRadius: 8 }} />
                  : <View style={{ width: 58, height: 82, borderRadius: 8, backgroundColor: tc('#efe6fb') }} />}
              </Pressable>
              <View style={{ flex: 1, gap: 3 }}>
                {item.place ? <Text style={{ color: tc('#b5650d'), fontWeight: '900' }}>🏆 {placeLabel(item.place)}</Text> : null}
                <Pressable accessibilityRole="link" onPress={() => router.push('/story/' + item.storyId)}>
                  <Text numberOfLines={2} style={{ fontWeight: '800', fontSize: 15, color: tc(ink) }}>{item.title}</Text>
                </Pressable>
                <Text numberOfLines={1} style={{ color: tc('#85627c'), fontSize: 13 }}>{item.author} · {storyTypeName(item.type)}</Text>
                <Text style={{ color: tc('#6b6472'), fontSize: 13 }}>{item.votes} phiếu</Text>
                <View style={{ flexDirection: 'row', gap: 8, marginTop: 4 }}>
                  {data.canVote && !item.mine ? (
                    <Pressable accessibilityRole="button" accessibilityState={{ selected: voted }} disabled={busy !== null} onPress={() => vote(item)}
                      accessibilityLabel={voted ? `Bỏ bình chọn ${item.title}` : `Bình chọn ${item.title}`}
                      style={{ minHeight: 36, paddingHorizontal: 14, borderRadius: 18, flexDirection: 'row', gap: 5, alignItems: 'center',
                        backgroundColor: tc(voted ? purple : '#f3e8ff') }}>
                      {busy === item.id ? <ActivityIndicator size="small" color={voted ? '#fff' : tc(purple)} />
                        : <Ionicons name={voted ? 'heart' : 'heart-outline'} size={16} color={voted ? '#fff' : tc(purple)} />}
                      <Text style={{ fontWeight: '800', color: voted ? '#fff' : tc(purple) }}>{voted ? 'Đã bình chọn' : 'Bình chọn'}</Text>
                    </Pressable>
                  ) : null}
                  {item.mine && c.phase === 'OPEN' ? (
                    <Pressable accessibilityRole="button" disabled={busy !== null} onPress={() => withdraw(item)}
                      style={{ minHeight: 36, paddingHorizontal: 14, borderRadius: 18, justifyContent: 'center', backgroundColor: tc('#fde8ee') }}>
                      <Text style={{ fontWeight: '800', color: tc('#9f2340') }}>Rút bài</Text>
                    </Pressable>
                  ) : null}
                  {item.mine ? <Text style={{ alignSelf: 'center', color: tc('#1d7a4d'), fontWeight: '700', fontSize: 13 }}>Truyện của bạn</Text> : null}
                </View>
              </View>
            </View>
          );
        }}
      />
      {picking ? (
        <EnterSheet contestId={c.id} onClose={() => setPicking(false)}
          onDone={(next) => { setPicking(false); setFresh(next); }} />
      ) : null}
    </View>
  );
}
