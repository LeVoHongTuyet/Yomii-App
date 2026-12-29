import { Ionicons } from '@expo/vector-icons';
import { useState } from 'react';
import { Modal, Pressable, ScrollView, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { c as tc } from '../hooks/useTheme';
import { formatPublishAt, parseLocal, scheduleDays, scheduleError, toLocalIso } from '../services/writer';
import Text from './ThemedText';

const ink = '#3f0b52';
const purple = '#8200d9';
const HOURS = Array.from({ length: 24 }, (_, h) => h);
const MINUTES = [0, 15, 30, 45];
const pad = (n) => String(n).padStart(2, '0');

function Chip({ label, on, onPress, disabled }) {
  return (
    <Pressable accessibilityRole="button" accessibilityState={{ selected: on, disabled }} disabled={disabled} onPress={onPress}
      style={{ minHeight: 40, minWidth: 52, paddingHorizontal: 12, borderRadius: 20, alignItems: 'center', justifyContent: 'center',
        backgroundColor: on ? tc(purple) : tc('#f2e9f6'), opacity: disabled ? 0.35 : 1 }}>
      <Text style={{ color: on ? '#fff' : tc(ink), fontWeight: '800' }}>{label}</Text>
    </Pressable>
  );
}

// Hẹn giờ đăng chương: hiện giờ đang hẹn, bấm để chọn ngày/giờ/phút hoặc bỏ hẹn.
// value: chuỗi giờ địa phương (publishAt từ máy chủ) hoặc null; onSave(isoHoặcNull) trả Promise.
export default function SchedulePicker({ value, scheduled, disabled, onSave }) {
  const { bottom } = useSafeAreaInsets();
  const [open, setOpen] = useState(false);
  const [pick, setPick] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const days = scheduleDays();

  function show() {
    const base = parseLocal(value) || new Date(Date.now() + 2 * 3600000);
    setPick({ day: toLocalIso(base).slice(0, 10), hour: base.getHours(), minute: MINUTES.reduce((a, m) => (m <= base.getMinutes() ? m : a), 0) });
    setError('');
    setOpen(true);
  }

  const chosen = pick ? parseLocal(`${pick.day}T${pad(pick.hour)}:${pad(pick.minute)}:00`) : null;

  async function save(clear) {
    const problem = clear ? null : scheduleError(chosen);
    if (problem) return setError(problem);
    setBusy(true);
    try {
      await onSave(clear ? null : toLocalIso(chosen));
      setOpen(false);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <Pressable accessibilityRole="button" disabled={disabled} onPress={show}
        style={{ flexDirection: 'row', alignItems: 'center', gap: 10, padding: 12, borderRadius: 14, borderWidth: 1,
          borderColor: tc(value ? '#bcd3ff' : '#e4cdde'), backgroundColor: tc(value ? '#eef4ff' : '#fff'), opacity: disabled ? 0.5 : 1 }}>
        <Ionicons name="alarm-outline" size={20} color={tc(value ? '#1d4ed8' : purple)} />
        <View style={{ flex: 1 }}>
          <Text style={{ fontWeight: '800', color: tc(ink) }}>{value ? `Hẹn đăng ${formatPublishAt(value)}` : 'Hẹn giờ đăng'}</Text>
          <Text style={{ fontSize: 12, color: tc('#6b6472') }}>
            {value ? (scheduled ? 'Đã duyệt, chương tự hiện đúng giờ này.' : 'Được duyệt trước giờ này thì chương chờ tới giờ mới hiện.')
              : 'Không hẹn thì chương hiện ngay khi được duyệt.'}
          </Text>
        </View>
        <Ionicons name="chevron-forward" size={18} color={tc('#a0869b')} />
      </Pressable>

      <Modal visible={open} transparent animationType="slide" onRequestClose={() => setOpen(false)}>
        <View style={{ flex: 1, justifyContent: 'flex-end', backgroundColor: '#16042066' }}>
          <Pressable accessibilityRole="button" accessibilityLabel="Đóng" style={{ flex: 1 }} onPress={() => setOpen(false)} />
          <View style={{ backgroundColor: tc('#fffcf8'), borderTopLeftRadius: 24, borderTopRightRadius: 24, padding: 18, paddingBottom: bottom + 14, gap: 10 }}>
            <Text style={{ fontSize: 19, fontWeight: '900', color: tc(ink) }}>Hẹn giờ đăng chương</Text>
            <Text style={{ fontWeight: '800', color: tc('#6b6472') }}>Ngày</Text>
            <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>
              {days.map((d) => <Chip key={d.key} label={d.label} on={pick?.day === d.key} onPress={() => setPick((p) => ({ ...p, day: d.key }))} />)}
            </ScrollView>
            <Text style={{ fontWeight: '800', color: tc('#6b6472') }}>Giờ</Text>
            <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>
              {HOURS.map((h) => <Chip key={h} label={pad(h) + 'h'} on={pick?.hour === h} onPress={() => setPick((p) => ({ ...p, hour: h }))} />)}
            </ScrollView>
            <Text style={{ fontWeight: '800', color: tc('#6b6472') }}>Phút</Text>
            <View style={{ flexDirection: 'row', gap: 8 }}>
              {MINUTES.map((m) => <Chip key={m} label={':' + pad(m)} on={pick?.minute === m} onPress={() => setPick((p) => ({ ...p, minute: m }))} />)}
            </View>
            {chosen ? <Text style={{ color: tc(ink) }}>Chương sẽ đăng lúc <Text style={{ fontWeight: '900' }}>{formatPublishAt(toLocalIso(chosen))}</Text></Text> : null}
            {error ? <Text accessibilityLiveRegion="polite" style={{ color: tc('#9f2340') }}>{error}</Text> : null}
            <View style={{ flexDirection: 'row', gap: 8, marginTop: 4 }}>
              {value ? (
                <Pressable accessibilityRole="button" disabled={busy} onPress={() => save(true)}
                  style={{ flex: 1, minHeight: 46, borderRadius: 23, alignItems: 'center', justifyContent: 'center', borderWidth: 1.5, borderColor: tc('#e7b9c6') }}>
                  <Text style={{ color: tc('#9f2340'), fontWeight: '800' }}>{scheduled ? 'Bỏ hẹn, đăng ngay' : 'Bỏ hẹn'}</Text>
                </Pressable>
              ) : null}
              <Pressable accessibilityRole="button" disabled={busy} onPress={() => save(false)}
                style={{ flex: 1, minHeight: 46, borderRadius: 23, alignItems: 'center', justifyContent: 'center', backgroundColor: tc(busy ? '#b9a5c2' : purple) }}>
                <Text style={{ color: '#fff', fontWeight: '800' }}>{busy ? 'Đang lưu…' : 'Lưu giờ hẹn'}</Text>
              </Pressable>
            </View>
          </View>
        </View>
      </Modal>
    </>
  );
}
