import { Pressable, Text, View } from 'react-native';
const purple = '#9000ca';
const filters = [
  ['', 'Tất cả'],
  ['COMIC', 'Truyện tranh'],
  ['NOVEL', 'Tiểu thuyết'],
];

export default function StoryTypes({ type, setType }) {
  return (
    <View
      style={[
        { flexDirection: 'row', alignItems: 'center' },
        { gap: 6, marginBottom: 14 },
      ]}
    >
      {filters.map(([value, label]) => (
        <Pressable
          key={value}
          accessibilityState={{ selected: type === value }}
          onPress={() => setType(value)}
          style={{
            flex: value ? 1.3 : 1,
            backgroundColor: type === value ? purple : '#efdefd',
            borderRadius: 24,
            paddingVertical: 10,
          }}
        >
          <Text
            numberOfLines={1}
            adjustsFontSizeToFit
            style={{
              textAlign: 'center',
              fontWeight: '700',
              fontSize: 15,
              color: type === value ? 'white' : '#18101c',
            }}
          >
            {label}
          </Text>
        </Pressable>
      ))}
    </View>
  );
}
