import { Pressable, StyleSheet, Text, View } from 'react-native';

import { useTheme } from '../hooks/useTheme';

const options = [
  ['light', 'Sáng'],
  ['dark', 'Tối'],
  ['system', 'Tự động'],
];

// Nút chọn dạng phân đoạn kiểu iOS: Sáng / Tối / Tự động (theo máy)
export default function ThemePicker() {
  const { mode, setMode, dark } = useTheme();
  return (
    <View accessibilityRole="radiogroup" style={[s.wrap, dark && s.wrapDark]}>
      {options.map(([value, label]) => {
        const active = mode === value;
        return (
          <Pressable
            key={value}
            accessibilityRole="radio"
            accessibilityState={{ checked: active }}
            accessibilityLabel={value === 'system' ? 'Tự động theo máy' : `Giao diện ${label.toLowerCase()}`}
            onPress={() => setMode(value)}
            style={[s.item, active && (dark ? s.activeDark : s.active)]}
          >
            <Text style={[s.text, dark && s.textDark, active && s.textActive, active && dark && s.textActiveDark]}>
              {label}
            </Text>
          </Pressable>
        );
      })}
    </View>
  );
}

const s = StyleSheet.create({
  wrap: { flexDirection: 'row', padding: 2, borderRadius: 10, backgroundColor: 'rgba(118,118,128,0.12)' },
  wrapDark: { backgroundColor: 'rgba(118,118,128,0.24)' },
  item: { minHeight: 34, minWidth: 48, paddingHorizontal: 10, alignItems: 'center', justifyContent: 'center', borderRadius: 8 },
  active: { backgroundColor: '#fff', boxShadow: '0 2px 6px rgba(0,0,0,0.12)' },
  activeDark: { backgroundColor: '#636366' },
  text: { fontSize: 13, fontWeight: '600', color: '#6b6472' },
  textDark: { color: '#aeaeb2' },
  textActive: { color: '#2b0f45' },
  textActiveDark: { color: '#fff' },
});
