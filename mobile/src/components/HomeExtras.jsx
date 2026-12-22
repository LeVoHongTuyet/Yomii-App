import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { Image, Pressable, ScrollView, View } from 'react-native';
import Text from './ThemedText';
import { c as tc, themed } from '../hooks/useTheme';

const themes = new Map([
  ['tam-hon', ['leaf', '#dcf6e8', '#157e60']],
  ['gia-dinh', ['heart', '#ffe2ec', '#c23b72']],
  ['hai-huoc', ['happy', '#fff0c5', '#a85c08']],
  ['giao-duc', ['school', '#dcefff', '#2267aa']],
  ['truyen-cho-be', ['balloon', '#f2e3ff', '#8b36ba']],
  ['truyen-ngu-ngon', ['book', '#ffdfd3', '#b64d2a']],
  ['thien-nhien', ['flower', '#dcf6e8', '#157e60']],
  ['muong-thu', ['paw', '#fff0c5', '#a85c08']],
]);
const defaultTheme = ['book-outline', '#f2e3ff', '#7019bc'];

// error, onRetry: khi chưa có thể loại nào mà tải lỗi thì báo và cho thử lại, không ẩn im lặng.
export function Categories({ categories, selected, onSelect, error, onRetry }) {
  if (!categories?.length) {
    if (!error) return null;
    return (
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Không tải được thể loại. Thử lại"
        onPress={onRetry}
        style={{ flexDirection: 'row', alignItems: 'center', gap: 8, minHeight: 48, marginTop: 14,
          paddingHorizontal: 14, borderRadius: 16, backgroundColor: tc('#fdecef') }}
      >
        <Ionicons name="cloud-offline-outline" size={20} color={tc('#ad2031')} />
        <Text style={{ flex: 1, color: tc('#ad2031') }}>Không tải được thể loại.</Text>
        <Text style={{ color: tc('#7019bc'), fontWeight: '800' }}>Thử lại</Text>
      </Pressable>
    );
  }
  return (
    <ScrollView
      horizontal
      showsHorizontalScrollIndicator={false}
      contentContainerStyle={{ gap: 10, paddingTop: 14, paddingBottom: 4 }}
    >
      {categories.map((category) => {
        const [icon, lightBg, lightColor] = themes.get(category.slug) ?? defaultTheme;
        const bg = tc(lightBg);
        const color = tc(lightColor);
        const active = category.id === selected?.id;
        return (
          <Pressable
            key={category.id}
            accessibilityRole="button"
            accessibilityLabel={category.name}
            accessibilityState={{ selected: active }}
            onPress={() => {
              if (!active) onSelect(category);
            }}
            style={{ alignItems: 'center', gap: 6, minWidth: 62 }}
          >
            <View
              style={{
                width: 50,
                height: 50,
                borderRadius: 18,
                alignItems: 'center',
                justifyContent: 'center',
                backgroundColor: bg,
                borderWidth: 2,
                borderColor: active ? color : bg,
              }}
            >
              <Ionicons name={icon} size={25} color={color} />
            </View>
            <Text style={{ fontSize: 12, fontWeight: '700', color: active ? color : tc('#35293e') }}>
              {category.name}
            </Text>
          </Pressable>
        );
      })}
    </ScrollView>
  );
}

const medals = themed(() => [
  [tc('#fff0a5'), tc('#ffc344'), tc('#623600')],
  [tc('#f8fbff'), tc('#bdcce1'), tc('#2f425e')],
  [tc('#ffdec3'), tc('#ec9b62'), tc('#692c10')],
]);
export function Rank({ index }) {
  const [light, dark, ink] = medals[index];
  return (
    <LinearGradient
      colors={[light, dark]}
      style={{
        position: 'absolute',
        top: 6,
        left: 5,
        flexDirection: 'row',
        alignItems: 'center',
        gap: 3,
        borderRadius: 9,
        paddingHorizontal: 6,
        paddingVertical: 4,
        borderWidth: 1,
        borderColor: tc('#ffffffaa'),
      }}
    >
      <Ionicons name="trophy" size={12} color={ink} />
      <Text style={{ fontSize: 11, fontWeight: '900', color: ink }}>TOP {index + 1}</Text>
    </LinearGradient>
  );
}

const quotes = [
  'Bạn cứ lớn lên theo nhịp của mình. Hoa trong cùng một khu vườn cũng nở vào những ngày khác nhau.',
  'Có những ngày, ngồi yên bên một người bạn đã là một cách rất hay để nói “mình ở đây”.',
  'Hôm nay, thử kể cho mình nghe một điều nhỏ xíu khiến bạn mỉm cười nhé.',
  'Bạn có thể gấp sách lại nghỉ một lát. Trang đang đọc vẫn sẽ chờ bạn.',
  'Một lời cảm ơn nói ra hôm nay có thể làm ấm cả buổi chiều của ai đó.',
  'Có lúc mình cũng cần được dỗ dành như hồi bé. Hôm nay hãy dịu dàng với mình một chút.',
  'Mỗi lần thử lại, bạn đã mang theo một điều mà lần đầu mình chưa biết.',
];
function today() {
  const d = new Date();
  return Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / 86400000;
}
export function Healing({ onPress, actionLabel }) {
  const [day, setDay] = useState(today);
  useFocusEffect(
    useCallback(() => {
      setDay(today());
      const timer = setInterval(() => setDay(today()), 60000);
      return () => clearInterval(timer);
    }, []),
  );
  return (
    <Pressable onPress={onPress} accessibilityRole="button" accessibilityLabel={actionLabel} style={{ marginTop: 8 }}>
      <LinearGradient
        colors={[tc('#eee2ff'), tc('#ffeaf4')]}
        start={{ x: 0, y: 0 }}
        end={{ x: 1, y: 1 }}
        style={{ padding: 17, borderRadius: 22, flexDirection: 'row', alignItems: 'center', gap: 8 }}
      >
        <View style={{ flex: 1, gap: 8 }}>
          <Text style={{ fontSize: 19, fontWeight: '900', color: tc('#552078') }}>Góc chữa lành</Text>
          <Text style={{ fontSize: 15, lineHeight: 22, color: tc('#50395f') }}>
            {quotes[day % quotes.length]}
          </Text>
          <Text style={{ fontWeight: '700', color: tc('#8500b4') }}>{actionLabel} ›</Text>
        </View>
        <Image
          source={require('../../assets/yomii.png')}
          resizeMode="contain"
          style={{ width: '26%', aspectRatio: 1 }}
        />
      </LinearGradient>
    </Pressable>
  );
}
