import { Ionicons } from '@expo/vector-icons';
import { LinearGradient } from 'expo-linear-gradient';
import { memo, useCallback, useEffect, useMemo, useRef, useSyncExternalStore } from 'react';
import { Platform, Pressable, ScrollView, Text, View } from 'react-native';
import { visibleOffset } from '../../services/narration';
import { Wave } from './AudioPanel';
import { lineHeight } from '../../services/readerPrefs';

const serif = Platform.OS === 'ios' ? 'Georgia' : 'serif';

// A boundary only updates the active sentence. A small same-color shadow adds
// weight without changing glyph widths or moving the surrounding words.
const Sentence = memo(function Sentence({ session, item, index, style, theme, tap, hold, measure }) {
  const current = useCallback(() => {
    const state = session.player.current();
    return state.index === index && state.playing ? state : null;
  }, [session, index]);
  const subscribe = useCallback(fn => session.subscribeSentence(index, fn), [session, index]);
  const active = useSyncExternalStore(subscribe, current);
  const start = active?.offset || 0;
  const end = start + (active?.length || 0);
  return (
    <Text onLayout={e => measure(index, e.nativeEvent.layout)}
      onTextLayout={e => measure(index, { lines: e.nativeEvent.lines })}
      onPress={tap ? () => tap(index) : undefined} onLongPress={hold ? () => hold(index) : undefined}
      style={[style, { marginTop: item.paragraph ? 13 : 0 }]}>
      <Text style={active ? { backgroundColor: theme.tint } : undefined}>
        {item.text.slice(0, start)}
        {end > start && <Text style={{ color: theme.accent, textShadowColor: theme.accent,
          textShadowOffset: { width: 0.7, height: 0 }, textShadowRadius: 0.2 }}>{item.text.slice(start, end)}</Text>}
        {item.text.slice(end)}
      </Text>
    </Text>
  );
});

export default function ReaderContent({ chapter, session, rows, theme, size, spacing, scrollProps, listen, toggle, open, setScrolled, explain }) {
  const ref = useRef(null);
  const positions = useRef([]);
  const measure = useCallback((index, data) => {
    positions.current[index] = { ...positions.current[index], ...data };
  }, []);
  const viewport = useRef(0);
  const restored = useRef(false);
  const target = useRef(session.y);
  const state = useSyncExternalStore(session.subscribe, session.player.current);
  const style = useMemo(() => ({ fontSize: size, lineHeight: lineHeight(size, spacing),
    color: theme.text, fontFamily: serif }), [theme, size, spacing]);
  const elements = useMemo(() => rows.map((item, index) => (
    <Sentence key={index} {...{ session, item, index, style, theme, measure }} tap={open ? listen : undefined} hold={explain} />
  )), [rows, session, style, theme, open, listen, measure, explain]);

  const follow = useCallback(() => {
    const { index, offset, playing } = session.player.current();
    const box = positions.current[index];
    const height = viewport.current;
    if (!playing || !box?.height || !height) return;
    let y = box.y, h = box.height;
    if (h > height * 0.72 && box.lines?.length) {
      let count = 0;
      const line = box.lines.find(l => { count += l.text.length; return count > offset; }) || box.lines.at(-1);
      y += line.y;
      h = line.height;
    }
    const next = visibleOffset(y, h, height, session.y);
    if (next !== null && Math.abs(next - target.current) > 2) {
      target.current = next;
      ref.current?.scrollTo({ y: next, animated: true });
    }
  }, [session]);

  useEffect(() => {
    if (!state.playing) return;
    const frame = requestAnimationFrame(follow);
    return () => cancelAnimationFrame(frame);
  }, [state, follow, size, spacing]);

  return (
    <ScrollView ref={ref} style={{ flex: 1 }} contentContainerStyle={{ paddingHorizontal: 24, paddingBottom: 52 }}
      {...scrollProps} onLayout={e => {
        viewport.current = e.nativeEvent.layout.height;
        scrollProps?.onLayout(e);
        follow();
      }}
      onScrollBeginDrag={() => { target.current = -1; }}
      onScroll={e => {
        setScrolled(e.nativeEvent.contentOffset.y > 100);
        if (restored.current) session.scroll(e.nativeEvent.contentOffset.y);
        scrollProps?.onScroll(e);
      }}
      onContentSizeChange={(w, h) => {
        scrollProps?.onContentSizeChange(w, h);
        if (!restored.current && h > 0) {
          restored.current = true;
          if (session.y > 0) ref.current?.scrollTo({ y: session.y, animated: false });
        }
        follow();
      }}>
      <View style={{ alignItems: 'center', gap: 8, paddingTop: 14, paddingBottom: 7 }}>
        <Text style={{ color: theme.accent, fontSize: 16, fontWeight: '800', letterSpacing: 0.8 }}>CHƯƠNG {chapter.number}</Text>
        {!!chapter.title && <Text style={{ fontFamily: serif, color: theme.ink, fontWeight: 'bold', fontSize: 32, textAlign: 'center' }}>{chapter.title}</Text>}
        {!!rows.length && <Pressable accessibilityRole="button" onPress={toggle}>
          <LinearGradient colors={['#9d42d3', '#8128bf']} style={{ flexDirection: 'row', alignItems: 'center',
            borderRadius: 24, gap: 9, paddingHorizontal: 18, minHeight: 48 }}>
            <Ionicons name="headset" size={19} color="white" />
            <Text style={{ color: 'white', fontWeight: '700', fontSize: 15 }}>
              {state.playing ? 'Đang đọc tự động' : state.ended ? 'Nghe lại' : open || state.index || state.offset ? 'Nghe tiếp' : 'Nghe truyện'}
            </Text>
            {state.playing ? <Wave /> : <Ionicons name="play" size={15} color="white" />}
          </LinearGradient>
        </Pressable>}
      </View>
      {rows.length ? elements : <Text style={style}>Chương này chưa có nội dung.</Text>}
    </ScrollView>
  );
}
