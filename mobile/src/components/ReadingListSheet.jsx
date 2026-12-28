import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import { useEffect, useState } from 'react';
import { ActivityIndicator, KeyboardAvoidingView, Modal, Platform, Pressable, ScrollView, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as api from '../data/api';
import { useAuth } from '../hooks/useAuth';
import { c as tc } from '../hooks/useTheme';
import Text from './ThemedText';

const ink = '#3f0b52';
const purple = '#8200d9';

// GM25: chọn danh sách đọc cho một truyện (bật/tắt từng danh sách, tạo danh sách mới ngay tại đây)
export default function ReadingListSheet({ storyId, visible, onClose }) {
  const { user, authed } = useAuth();
  const { bottom } = useSafeAreaInsets();
  const [lists, setLists] = useState(null);
  const [error, setError] = useState('');
  const [name, setName] = useState('');
  const [busy, setBusy] = useState(null);

  useEffect(() => {
    if (!visible || !user) return;
    let active = true;
    authed(api.getReadingLists, storyId)
      .then((items) => { if (active) { setLists(items); setError(''); } })
      .catch((e) => { if (active) setError(e.message); });
    return () => { active = false; };
  }, [visible, user, authed, storyId]);

  useEffect(() => {
    if (visible && !user) {
      onClose();
      router.push('/login');
    }
  }, [visible, user, onClose]);

  async function toggle(list) {
    if (busy) return;
    setBusy(list.id);
    setError('');
    try {
      const next = await authed(api.setInReadingList, list.id, storyId, !list.contains);
      setLists((items) => items.map((l) => (l.id === list.id ? next : l)));
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(null);
    }
  }

  async function create() {
    const clean = name.trim();
    if (!clean || busy) return;
    setBusy('new');
    setError('');
    try {
      const made = await authed(api.createReadingList, { name: clean });
      const added = await authed(api.setInReadingList, made.id, storyId, true);
      setLists((items) => [added, ...(items || [])]);
      setName('');
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(null);
    }
  }

  return (
    <Modal visible={visible && !!user} transparent animationType="slide" onRequestClose={onClose}>
      <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined}
        style={{ flex: 1, justifyContent: 'flex-end', backgroundColor: '#16042066' }}>
        <Pressable accessibilityRole="button" accessibilityLabel="Đóng" style={{ flex: 1 }} onPress={onClose} />
        <View style={{ maxHeight: '80%', backgroundColor: tc('#fffcf8'), borderTopLeftRadius: 26, borderTopRightRadius: 26,
          padding: 20, paddingBottom: bottom + 16, gap: 8 }}>
          <View style={{ flexDirection: 'row', alignItems: 'center' }}>
            <Text style={{ flex: 1, fontSize: 20, fontWeight: '900', color: tc(ink) }}>Thêm vào danh sách</Text>
            <Pressable accessibilityRole="button" accessibilityLabel="Đóng" onPress={onClose} hitSlop={8}
              style={{ width: 44, height: 44, alignItems: 'center', justifyContent: 'center' }}>
              <Ionicons name="close" size={24} color={tc(ink)} />
            </Pressable>
          </View>
          <View style={{ flexDirection: 'row', gap: 8 }}>
            <TextInput value={name} onChangeText={setName} maxLength={60} returnKeyType="done" onSubmitEditing={create}
              accessibilityLabel="Tên danh sách mới" placeholder="Danh sách mới, vd. Truyện buồn" placeholderTextColor={tc('#a0869b')}
              style={{ flex: 1, minHeight: 46, borderRadius: 14, borderWidth: 1, borderColor: tc('#e4cdde'), paddingHorizontal: 12, color: tc(ink), fontSize: 15 }} />
            <Pressable accessibilityRole="button" accessibilityLabel="Tạo danh sách" disabled={!name.trim() || !!busy} onPress={create}
              style={{ minHeight: 46, paddingHorizontal: 16, borderRadius: 14, justifyContent: 'center',
                backgroundColor: !name.trim() || busy ? tc('#c9b3d6') : tc(purple) }}>
              {busy === 'new' ? <ActivityIndicator color="#fff" /> : <Text style={{ color: '#fff', fontWeight: '900' }}>Tạo</Text>}
            </Pressable>
          </View>
          {error ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{error}</Text> : null}
          {!lists && !error ? <ActivityIndicator color={tc(purple)} style={{ margin: 20 }} /> : null}
          <ScrollView keyboardShouldPersistTaps="handled">
            {lists?.map((list) => (
              <Pressable key={list.id} accessibilityRole="checkbox" accessibilityState={{ checked: !!list.contains, busy: busy === list.id }}
                onPress={() => toggle(list)} style={{ flexDirection: 'row', alignItems: 'center', gap: 12, minHeight: 52 }}>
                <Ionicons name={list.contains ? 'checkbox' : 'square-outline'} size={24} color={tc(purple)} />
                <View style={{ flex: 1 }}>
                  <Text numberOfLines={1} style={{ fontSize: 16, fontWeight: '700', color: tc(ink) }}>{list.name}</Text>
                  <Text style={{ color: tc('#85627c'), fontSize: 13 }}>{list.count} truyện{list.shared ? ' · đang chia sẻ' : ''}</Text>
                </View>
                {busy === list.id ? <ActivityIndicator color={tc(purple)} /> : null}
              </Pressable>
            ))}
            {lists && !lists.length ? <Text style={{ color: tc('#85627c'), paddingVertical: 10 }}>Bạn chưa có danh sách nào. Đặt tên rồi bấm Tạo.</Text> : null}
          </ScrollView>
          <Pressable accessibilityRole="button" onPress={() => { onClose(); router.push('/reading-lists'); }}
            style={{ minHeight: 44, justifyContent: 'center' }}>
            <Text style={{ color: tc(purple), fontWeight: '800' }}>Quản lý danh sách đọc ›</Text>
          </Pressable>
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}
