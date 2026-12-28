import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, KeyboardAvoidingView, Modal, Pressable, ScrollView, Text, TextInput, View } from 'react-native';
import * as api from '../../data/api';
import { useAuth } from '../../hooks/useAuth';
import { phrase, pick, suggestions, words } from '../../services/aiAssist';
import { Action } from './AudioPanel';

const row = { flexDirection: 'row', alignItems: 'center' };
const tabs = [['ask', 'Hỏi đáp', 'chatbubbles-outline'], ['people', 'Nhân vật', 'people-outline'], ['explain', 'Giải nghĩa', 'book-outline']];

// Trợ lý AI trong trình đọc truyện chữ: AI2 hỏi đáp, AI5 thẻ nhân vật, AI4 giải nghĩa từ khó.
// Mọi câu trả lời chỉ dựa trên các chương tới chương đang đọc.
export default function ReaderAssistant({ visible, onClose, chapter, theme, bottom, start }) {
  return (
    <Modal visible={visible} transparent animationType="slide" onRequestClose={onClose}>
      {/* Mỗi lần mở là một phiên mới, mở đúng thẻ được yêu cầu */}
      {visible && <Sheet key={start?.id} {...{ onClose, chapter, theme, bottom, start }} />}
    </Modal>
  );
}

function Sheet({ onClose, chapter, theme, bottom, start }) {
  const { user } = useAuth();
  const [tab, setTab] = useState(start?.tab || 'ask');
  return (
    <KeyboardAvoidingView behavior="padding" style={{ flex: 1, justifyContent: 'flex-end', backgroundColor: '#16042055' }}>
        <Pressable accessibilityRole="button" accessibilityLabel="Đóng" style={{ flex: 1 }} onPress={onClose} />
        <View style={{ backgroundColor: theme.paper, borderTopLeftRadius: 28, borderTopRightRadius: 28,
          paddingHorizontal: 20, paddingBottom: bottom + 12, height: '78%' }}>
          <View style={[row, { justifyContent: 'space-between', marginTop: 8 }]}>
            <View style={[row, { gap: 8 }]}>
              <Ionicons name="sparkles" size={20} color={theme.accent} />
              <Text style={{ color: theme.ink, fontWeight: '800', fontSize: 20 }}>Trợ lý AI</Text>
            </View>
            <Action name="close" label="Đóng" color={theme.ink} onPress={onClose} />
          </View>
          <Text style={{ color: theme.ink, opacity: 0.65, fontSize: 13, marginBottom: 10 }}>
            Chỉ dựa trên các chương tới chương {chapter.number}, không lộ nội dung phía sau.
          </Text>
          {!user ? <View style={{ gap: 12, paddingVertical: 20 }}>
            <Text style={{ color: theme.ink, fontSize: 16 }}>Đăng nhập để hỏi đáp, xem nhân vật và giải nghĩa từ khó.</Text>
            <Pressable accessibilityRole="button" onPress={() => { onClose(); router.push('/login'); }}
              style={{ alignSelf: 'flex-start', minHeight: 44, paddingHorizontal: 20, borderRadius: 22, justifyContent: 'center', backgroundColor: theme.accent }}>
              <Text style={{ color: theme.paper, fontWeight: '800' }}>Đăng nhập</Text>
            </Pressable>
          </View> : <>
            <View accessibilityRole="tablist" style={[row, { gap: 6, marginBottom: 10 }]}>
              {tabs.map(([key, label, icon]) => {
                const active = tab === key;
                return (
                  <Pressable key={key} accessibilityRole="tab" accessibilityState={{ selected: active }} onPress={() => setTab(key)}
                    style={[row, { flex: 1, gap: 5, justifyContent: 'center', minHeight: 42, borderRadius: 21,
                      backgroundColor: active ? theme.accent : theme.sheet }]}>
                    <Ionicons name={icon} size={16} color={active ? theme.paper : theme.ink} />
                    <Text style={{ color: active ? theme.paper : theme.ink, fontWeight: '800', fontSize: 14 }}>{label}</Text>
                  </Pressable>
                );
              })}
            </View>
            <View style={{ flex: 1, display: tab === 'ask' ? 'flex' : 'none' }}><Ask chapter={chapter} theme={theme} /></View>
            {tab === 'people' && <People chapter={chapter} theme={theme} />}
            <View style={{ flex: 1, display: tab === 'explain' ? 'flex' : 'none' }}>
              <Explain chapter={chapter} theme={theme} start={start} />
            </View>
          </>}
        </View>
      </KeyboardAvoidingView>
  );
}

function Busy({ theme, text }) {
  return (
    <View style={[row, { gap: 8, paddingVertical: 10 }]} accessibilityLiveRegion="polite">
      <ActivityIndicator color={theme.accent} />
      <Text style={{ color: theme.ink, opacity: 0.75 }}>{text}</Text>
    </View>
  );
}

function Ask({ chapter, theme }) {
  const { authed } = useAuth();
  const [question, setQuestion] = useState('');
  const [items, setItems] = useState([]);
  const [busy, setBusy] = useState(false);
  const list = useRef(null);
  async function send(text = question) {
    const q = text.trim();
    if (!q || busy) return;
    setBusy(true);
    setQuestion('');
    try {
      const answer = await authed(api.askChapter, chapter.id, q);
      setItems(previous => [...previous, { q, a: answer.answer }]);
    } catch (e) {
      setItems(previous => [...previous, { q, a: e.message || 'Chưa trả lời được, thử lại sau nhé.', error: true }]);
    } finally {
      setBusy(false);
      setTimeout(() => list.current?.scrollToEnd({ animated: true }), 50);
    }
  }
  return (
    <View style={{ flex: 1, gap: 8 }}>
      <ScrollView ref={list} style={{ flex: 1 }} contentContainerStyle={{ gap: 12, paddingBottom: 8 }} keyboardShouldPersistTaps="handled">
        {!items.length && <View style={{ gap: 8 }}>
          <Text style={{ color: theme.ink, opacity: 0.75 }}>Hỏi về nhân vật, tình tiết trong các chương bạn đã đọc. Ví dụ:</Text>
          {suggestions.map(s => (
            <Pressable key={s} accessibilityRole="button" onPress={() => send(s)}
              style={{ alignSelf: 'flex-start', paddingHorizontal: 14, paddingVertical: 9, borderRadius: 18, borderWidth: 1, borderColor: theme.track }}>
              <Text style={{ color: theme.accent, fontWeight: '700' }}>{s}</Text>
            </Pressable>
          ))}
        </View>}
        {items.map((item, i) => (
          <View key={i} style={{ gap: 6 }}>
            <View style={{ alignSelf: 'flex-end', maxWidth: '85%', padding: 10, borderRadius: 16, backgroundColor: theme.accent }}>
              <Text style={{ color: theme.paper, fontSize: 15 }}>{item.q}</Text>
            </View>
            <View style={{ alignSelf: 'flex-start', maxWidth: '92%', padding: 12, borderRadius: 16, backgroundColor: theme.sheet }}>
              <Text style={{ color: item.error ? '#c0392b' : theme.ink, fontSize: 15, lineHeight: 22 }}>{item.a}</Text>
            </View>
          </View>
        ))}
        {busy && <Busy theme={theme} text="AI đang đọc lại các chương…" />}
      </ScrollView>
      <View style={[row, { gap: 8, paddingLeft: 14, borderRadius: 24, backgroundColor: theme.sheet }]}>
        <TextInput value={question} onChangeText={setQuestion} maxLength={300} placeholder="Hỏi về truyện…"
          placeholderTextColor={theme.track} accessibilityLabel="Câu hỏi về truyện" returnKeyType="send"
          onSubmitEditing={() => send()} style={{ flex: 1, minHeight: 48, color: theme.ink, fontSize: 16 }} />
        <Action name="send" label="Gửi câu hỏi" color={question.trim() && !busy ? theme.accent : theme.track} onPress={() => send()} />
      </View>
    </View>
  );
}

function People({ chapter, theme }) {
  const { authed } = useAuth();
  const [state, setState] = useState({ busy: true });
  useEffect(() => {
    let live = true;
    authed(api.getCharacters, chapter.id)
      .then(data => { if (live) setState({ data }); })
      .catch(e => { if (live) setState({ error: e.message || 'Chưa lập được thẻ nhân vật.' }); });
    return () => { live = false; };
  }, [authed, chapter.id]);
  if (state.busy) return <Busy theme={theme} text="AI đang lập thẻ nhân vật…" />;
  if (state.error) return <Text style={{ color: '#c0392b', paddingVertical: 10 }}>{state.error}</Text>;
  const people = state.data.characters || [];
  return (
    <ScrollView style={{ flex: 1 }} contentContainerStyle={{ gap: 10, paddingBottom: 10 }}>
      {!people.length && <Text style={{ color: theme.ink, opacity: 0.75 }}>Chưa thấy nhân vật nào trong các chương đã đọc.</Text>}
      {people.map(person => (
        <View key={person.name} style={{ padding: 14, borderRadius: 18, backgroundColor: theme.sheet, gap: 4 }}>
          <View style={[row, { gap: 10 }]}>
            <View style={{ width: 38, height: 38, borderRadius: 19, alignItems: 'center', justifyContent: 'center', backgroundColor: theme.tint }}>
              <Text style={{ color: theme.accent, fontWeight: '900', fontSize: 17 }}>{person.name.slice(0, 1).toUpperCase()}</Text>
            </View>
            <View style={{ flex: 1 }}>
              <Text style={{ color: theme.ink, fontWeight: '900', fontSize: 16 }}>{person.name}</Text>
              {!!person.role && <Text style={{ color: theme.accent, fontSize: 13, fontWeight: '700' }}>{person.role}</Text>}
            </View>
          </View>
          {!!person.about && <Text style={{ color: theme.ink, lineHeight: 21 }}>{person.about}</Text>}
          {!!person.relations?.length && <View style={[row, { flexWrap: 'wrap', gap: 6, marginTop: 4 }]}>
            {person.relations.map(r => (
              <View key={r.name + r.relation} style={{ paddingHorizontal: 10, paddingVertical: 4, borderRadius: 12, borderWidth: 1, borderColor: theme.track }}>
                <Text style={{ color: theme.ink, fontSize: 13 }}>{r.name}{r.relation ? ' · ' + r.relation : ''}</Text>
              </View>
            ))}
          </View>}
        </View>
      ))}
      <Text style={{ color: theme.ink, opacity: 0.55, fontSize: 12 }}>Thẻ nhân vật do AI lập, có thể chưa chính xác hoàn toàn.</Text>
    </ScrollView>
  );
}

function Explain({ chapter, theme, start }) {
  const { authed } = useAuth();
  const sentence = start?.sentence || '';
  const list = words(sentence);
  const [selection, setSelection] = useState(null);
  const [term, setTerm] = useState('');
  const [state, setState] = useState({});
  async function explain(text) {
    const value = text.trim();
    if (!value || state.busy) return;
    setState({ busy: true });
    try {
      setState({ result: await authed(api.explainTerm, chapter.id, value, start?.context || sentence) });
    } catch (e) {
      setState({ error: e.message || 'Chưa giải nghĩa được.' });
    }
  }
  function choose(index) {
    const next = pick(selection, index);
    setSelection(next);
    setTerm(phrase(list, next));
  }
  return (
    <ScrollView style={{ flex: 1 }} contentContainerStyle={{ gap: 10, paddingBottom: 10 }} keyboardShouldPersistTaps="handled">
      <Text style={{ color: theme.ink, opacity: 0.75 }}>
        {list.length ? 'Chạm một từ, chạm thêm từ khác để chọn cả cụm:' : 'Nhấn giữ một câu trong truyện để chọn từ, hoặc gõ từ cần giải nghĩa:'}
      </Text>
      {!!list.length && <View style={[row, { flexWrap: 'wrap', gap: 6 }]}>
        {list.map((word, i) => {
          const on = selection && i >= selection.start && i <= selection.end;
          return (
            <Pressable key={i} accessibilityRole="button" accessibilityState={{ selected: !!on }} onPress={() => choose(i)}
              style={{ paddingHorizontal: 10, paddingVertical: 7, borderRadius: 12, backgroundColor: on ? theme.accent : theme.sheet }}>
              <Text style={{ color: on ? theme.paper : theme.ink, fontSize: 16 }}>{word}</Text>
            </Pressable>
          );
        })}
      </View>}
      <View style={[row, { gap: 8, paddingLeft: 14, borderRadius: 24, backgroundColor: theme.sheet }]}>
        <TextInput value={term} onChangeText={value => { setTerm(value); setSelection(null); }} maxLength={120}
          placeholder="Từ hoặc cụm từ" placeholderTextColor={theme.track} accessibilityLabel="Từ cần giải nghĩa"
          returnKeyType="search" onSubmitEditing={() => explain(term)} style={{ flex: 1, minHeight: 48, color: theme.ink, fontSize: 16 }} />
        <Pressable accessibilityRole="button" disabled={!term.trim() || state.busy} onPress={() => explain(term)}
          style={{ minHeight: 40, paddingHorizontal: 16, marginRight: 4, borderRadius: 20, justifyContent: 'center',
            backgroundColor: term.trim() ? theme.accent : theme.track }}>
          <Text style={{ color: theme.paper, fontWeight: '800' }}>Giải nghĩa</Text>
        </Pressable>
      </View>
      {state.busy && <Busy theme={theme} text="Đang tra nghĩa…" />}
      {!!state.error && <Text style={{ color: '#c0392b' }}>{state.error}</Text>}
      {!!state.result && <View accessibilityLiveRegion="polite" style={{ padding: 14, borderRadius: 18, backgroundColor: theme.sheet, gap: 6 }}>
        <Text style={{ color: theme.accent, fontWeight: '900', fontSize: 18 }}>{state.result.term}</Text>
        <Text style={{ color: theme.ink, fontSize: 16, lineHeight: 23 }}>{state.result.meaning}</Text>
        {!!state.result.detail && <Text style={{ color: theme.ink, opacity: 0.75, lineHeight: 21 }}>{state.result.detail}</Text>}
      </View>}
    </ScrollView>
  );
}
