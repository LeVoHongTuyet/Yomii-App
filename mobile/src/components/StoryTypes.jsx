import { Pressable, Text, View } from 'react-native';
import { storyTypes } from '../services/storyType';
import { useTheme } from '../hooks/useTheme';

const purple = '#9000ca';
const filters = [
  ['', 'Tất cả'],
  ['COMIC', storyTypes.COMIC],
  ['NOVEL', storyTypes.NOVEL],
];

export default function StoryTypes({ type, setType }) {
  const tm = useTheme();
  return (
    <View
      style={[
        { flexDirection: 'row', alignItems: 'center' },
        { gap: 6, marginBottom: 10 },
      ]}
    >
      {filters.map(([value, label]) => (
        <Pressable
          key={value}
          accessibilityRole="button"
          accessibilityState={{ selected: type === value }}
          onPress={() => setType(value)}
          style={{
            flex: value ? 1.3 : 1,
            backgroundColor: type === value ? purple : tm.bg('#efdefd'),
            borderRadius: 24,
            minHeight: 48,
            justifyContent: 'center',
}}
        >
          <Text
            numberOfLines={1}
            adjustsFontSizeToFit
            style={{
              textAlign: 'center',
              fontWeight: '700',
              fontSize: 15,
              color: type === value ? 'white' : tm.fg('#18101c'),
            }}
          >
            {label}
          </Text>
        </Pressable>
      ))}
    </View>
  );
}
