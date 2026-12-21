import { Ionicons } from '@expo/vector-icons';
import Slider from '@react-native-community/slider';
import { LinearGradient } from 'expo-linear-gradient';
import { useEffect, useMemo, useState } from 'react';
import { Animated, Image, PanResponder, Pressable, StyleSheet, Text, View } from 'react-native';

export function Action({ name, label, onPress, disabled, color, size = 26 }) {
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={label} disabled={disabled}
      onPress={onPress} style={[s.action, { opacity: disabled ? 0.32 : 1 }]}>
      <Ionicons name={name} size={size} color={color} />
    </Pressable>
  );
}

export function Wave() {
  const [pulse] = useState(() => new Animated.Value(0));
  useEffect(() => {
    const loop = Animated.loop(Animated.sequence([1, 0].map(toValue =>
      Animated.timing(pulse, { toValue, duration: 410, useNativeDriver: true, isInteraction: false }))));
    loop.start();
    return () => loop.stop();
  }, [pulse]);
  return (
    <View style={[s.row, { gap: 3 }]}>
      {[8, 13, 18, 12, 7].map((height, i) => (
        <Animated.View key={i} style={{ height, width: 3, borderRadius: 4, backgroundColor: 'white',
          transform: [{ scaleY: pulse.interpolate({ inputRange: [0, 1], outputRange: i % 2 ? [0.4, 1.2] : [1, 0.45] }) }] }} />
      ))}
    </View>
  );
}

export function speed(rate) {
  return (Number.isInteger(rate) ? rate.toFixed(1) : rate) + '×';
}

function voiceLabel(voice) {
  const code = voice?.name?.match(/^vi-vn-x-([a-z]+)-(network|local)$/i);
  return code ? 'Tiếng Việt · ' + code[1].toUpperCase() : voice?.name || 'Giọng đọc';
}

export default function AudioPanel({ theme, state, player, rows, menu, bottom, toggle, compact, collapse, close }) {
  const [drag, setDrag] = useState(null);
  const [slide] = useState(() => new Animated.Value(1));
  useEffect(() => {
    Animated.timing(slide, { toValue: 0, duration: 250, useNativeDriver: true }).start();
  }, [slide]);
  const handle = useMemo(() => PanResponder.create({
    onMoveShouldSetPanResponder: (_, g) => Math.abs(g.dy) > 6,
    onPanResponderRelease: (_, g) => { if (Math.abs(g.dy) > 10) collapse(g.dy > 0); },
  }), [collapse]);
  const { voice, rate, playing, index, offset, ended, timer } = state;
  const progress = ended ? 1 : (rows[index].start + offset) / state.total;
  const controls = { color: theme.ink };
  return (
    <Animated.View style={[s.sheet, { backgroundColor: theme.sheet, paddingBottom: Math.max(bottom, 9),
      transform: [{ translateY: slide.interpolate({ inputRange: [0, 1], outputRange: [0, 260] }) }] }]}>
      <Pressable accessibilityRole="button" accessibilityLabel={compact ? 'Mở rộng' : 'Thu gọn'} onPress={() => collapse(!compact)}
        {...handle.panHandlers} style={{ alignItems: 'center', justifyContent: 'center', minHeight: 48 }}>
        <View style={{ width: 42, height: 5, borderRadius: 6, backgroundColor: '#cda5df' }} />
      </Pressable>
      {!compact && <>
        <View style={[s.row, { gap: 9 }]}>
          <Image resizeMode="contain" source={require('../../../assets/listening-mascot.png')}
            style={{ width: '29%', aspectRatio: 1.5 }} />
          <Pressable accessibilityRole="button" onPress={() => menu('voice')} style={[s.pill, { backgroundColor: theme.tint, flex: 1 }]}>
            <Text numberOfLines={1} style={[s.label, { color: theme.ink, flexShrink: 1 }]}>{voiceLabel(voice)}</Text>
            <Ionicons name="chevron-down" size={17} color={theme.ink} />
          </Pressable>
          <Pressable accessibilityRole="button" accessibilityLabel={'Tốc độ đọc ' + speed(rate)} onPress={() => menu('rate')} style={[s.pill, { borderWidth: 1, borderColor: theme.accent }]}>
            <Text style={[s.label, { color: theme.ink }]}>{speed(rate)}</Text>
          </Pressable>
        </View>
        <Slider accessibilityLabel="Vị trí nghe" style={{ height: 48, marginHorizontal: -7 }}
          minimumTrackTintColor={theme.accent} maximumTrackTintColor={theme.track} thumbTintColor={theme.accent}
          minimumValue={0} maximumValue={1} value={drag ?? progress}
          onSlidingStart={setDrag} onValueChange={setDrag} onSlidingComplete={value => {
            player.seek(value);
            setDrag(null);
          }} />
        <View style={s.row}>
          <Text style={{ color: theme.ink }}>{Math.floor((drag ?? progress) * 100)}%</Text>
          <Text style={{ color: theme.ink }}>{timer ? timer === -1 ? 'Hết chương' : 'Hẹn tắt · ' + timer + ' phút' : '100%'}</Text>
        </View>
      </>}
      <View style={[s.row, { marginTop: compact ? 0 : 6 }]}>
        {compact ? <Action {...controls} name="close" label="Đóng trình nghe" onPress={close} />
          : <Action color={timer ? theme.accent : theme.ink} name="time-outline" label="Hẹn giờ tắt" onPress={() => menu('timer')} />}
        <Action {...controls} name="play-back-outline" label="Câu trước" disabled={!index} onPress={() => player.jump(index - 1)} />
        <Pressable accessibilityRole="button" accessibilityLabel={playing ? 'Tạm dừng' : 'Phát'} onPress={toggle}>
          <LinearGradient colors={['#9824df', '#6500b8']} style={[s.action, { width: 56, height: 56, borderRadius: 28 }]}>
            <Ionicons name={playing ? 'pause' : 'play'} color="white" size={29} />
          </LinearGradient>
        </Pressable>
        <Action {...controls} name="play-forward-outline" label="Câu sau" disabled={index + 1 >= rows.length} onPress={() => player.jump(index + 1)} />
        <Action {...controls} name="list" label="Mục lục" onPress={() => menu('chapters')} />
      </View>
    </Animated.View>
  );
}

const s = StyleSheet.create({
  sheet: { paddingHorizontal: 21, borderTopLeftRadius: 32, borderTopRightRadius: 32,
    shadowColor: '#3a0d4d', shadowOpacity: 0.12, shadowRadius: 12, shadowOffset: { width: 0, height: -3 }, elevation: 10 },
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  action: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  pill: { flexDirection: 'row', gap: 5, justifyContent: 'center', alignItems: 'center', paddingHorizontal: 11,
    minHeight: 48, borderRadius: 24 },
  label: { fontSize: 15, fontWeight: '700' },
});
