import { Pressable, Text, View } from 'react-native';
import { COMIC_MODES, FONT_SIZES, SPACINGS, THEMES } from '../../services/readerPrefs';
import { storyTypeName } from '../../services/storyType';

// Màu nền mẫu cho từng lựa chọn nền.
export const PAPERS = { light: '#fff9f5', sepia: '#f3e5c8', dark: '#201925', system: null };

function Group({ title, colors, children }) {
  return (
    <View style={{ gap: 8 }}>
      <Text style={{ color: colors.ink, fontWeight: '800', fontSize: 15 }}>{title}</Text>
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>{children}</View>
    </View>
  );
}

function Chip({ label, selected, onPress, colors, swatch, a11y }) {
  return (
    <Pressable accessibilityRole="button" accessibilityState={{ selected }} accessibilityLabel={a11y || label}
      onPress={onPress}
      style={{ minHeight: 44, minWidth: 48, paddingHorizontal: 14, borderRadius: 22, borderWidth: 1.5,
        flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 7,
        borderColor: selected ? colors.accent : colors.line, backgroundColor: selected ? colors.tint : 'transparent' }}>
      {swatch !== undefined && (
        <View style={{ width: 18, height: 18, borderRadius: 9, borderWidth: 1, borderColor: colors.line,
          backgroundColor: swatch || PAPERS.light, overflow: 'hidden' }}>
          {!swatch && <View style={{ position: 'absolute', right: 0, top: 0, bottom: 0, width: 9, backgroundColor: PAPERS.dark }} />}
        </View>
      )}
      <Text style={{ color: selected ? colors.accent : colors.ink, fontWeight: selected ? '800' : '600', fontSize: 15 }}>
        {label}
      </Text>
    </Pressable>
  );
}

// sections: các nhóm cần hiện ('size', 'spacing', 'theme', 'comic').
export default function ReaderSettings({ prefs, onChange, colors, sections = ['size', 'spacing', 'theme'] }) {
  return (
    <View style={{ gap: 18 }}>
      {sections.includes('size') && (
        <Group title="Cỡ chữ" colors={colors}>
          {FONT_SIZES.map(size => (
            <Chip key={size} label={String(size)} a11y={'Cỡ chữ ' + size} colors={colors}
              selected={prefs.size === size} onPress={() => onChange({ size })} />
          ))}
        </Group>
      )}
      {sections.includes('spacing') && (
        <Group title="Giãn dòng" colors={colors}>
          {SPACINGS.map(([spacing, label]) => (
            <Chip key={spacing} label={label} a11y={'Giãn dòng ' + label.toLowerCase()} colors={colors}
              selected={prefs.spacing === spacing} onPress={() => onChange({ spacing })} />
          ))}
        </Group>
      )}
      {sections.includes('theme') && (
        <Group title="Màu nền" colors={colors}>
          {THEMES.map(([theme, label]) => (
            <Chip key={theme} label={label} a11y={'Nền ' + label.toLowerCase()} colors={colors} swatch={PAPERS[theme]}
              selected={prefs.theme === theme} onPress={() => onChange({ theme })} />
          ))}
        </Group>
      )}
      {sections.includes('comic') && (
        <Group title={storyTypeName('COMIC')} colors={colors}>
          {COMIC_MODES.map(([comic, label]) => (
            <Chip key={comic} label={label} colors={colors}
              selected={prefs.comic === comic} onPress={() => onChange({ comic })} />
          ))}
        </Group>
      )}
    </View>
  );
}
