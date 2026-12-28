import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { Image, Pressable, ScrollView, Text, View } from 'react-native';
import { useTheme } from '../hooks/useTheme';

const themes = new Map([
  ['tam-hon', ['leaf', '#dcf6e8', '#157e60']],
  ['gia-dinh', ['heart', '#ffe2ec', '#c23b72']],
  ['hai-huoc', ['happy', '#fff0c5', '#a85c08']],
  ['giao-duc', ['school', '#dcefff', '#2267aa']],
  ['truyen-cho-be', ['balloon', '#f2e3ff', '#8b36ba']],
  ['truyen-ngu-ngon', ['bulb', '#ffdfd3', '#b64d2a']],
  ['thien-nhien', ['flower', '#dcf6e8', '#157e60']],
  ['muong-thu', ['paw', '#fff0c5', '#a85c08']],
  ['am-nhac', ['musical-notes', '#e3e6ff', '#4b4fc4']],
  ['bep-nha', ['restaurant', '#ffe8d6', '#c05a14']],
  ['cam-xuc', ['sparkles', '#ffe2ec', '#c23b72']],
  ['meo-con', ['fish', '#dcefff', '#2267aa']],
  ['sach-va-ban-nho', ['library', '#f2e3ff', '#7019bc']],
  ['the-thao', ['football', '#dcf6e8', '#157e60']],
  ['truyen-dan-gian', ['bonfire', '#ffdfd3', '#b64d2a']],
  ['vui-choi', ['extension-puzzle', '#fff0c5', '#a85c08']],
]);
const defaultTheme = ['bookmark', '#f2e3ff', '#7019bc'];

// [icon, màu nền, màu chữ] của một thể loại, dùng chung cho các nhãn thể loại
export function categoryTheme(slug) {
  return themes.get(slug) ?? defaultTheme;
}

// error, onRetry: khi chưa có thể loại nào mà tải lỗi thì báo và cho thử lại, không ẩn im lặng.
export function Categories({ categories, selected, onSelect, error, onRetry }) {
  const tm = useTheme();
  if (!categories?.length) {
    if (!error) return null;
    return (
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Không tải được thể loại. Thử lại"
        onPress={onRetry}
        style={{ flexDirection: 'row', alignItems: 'center', gap: 8, minHeight: 48, marginTop: 14,
          paddingHorizontal: 14, borderRadius: 16, backgroundColor: tm.bg('#fdecef') }}
      >
        <Ionicons name="cloud-offline-outline" size={20} color={tm.fg('#ad2031')} />
        <Text style={{ flex: 1, color: tm.fg('#ad2031') }}>Không tải được thể loại.</Text>
        <Text style={{ color: tm.fg('#7019bc'), fontWeight: '800' }}>Thử lại</Text>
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
        const bg = tm.bg(lightBg);
        const color = tm.fg(lightColor);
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
            <Text style={{ fontSize: 12, fontWeight: '700', color: active ? color : tm.fg('#35293e') }}>
              {category.name}
            </Text>
          </Pressable>
        );
      })}
    </ScrollView>
  );
}

// Một kiểu huy hiệu chung cho cả 3 hạng, cùng tông tím của app để trang không bị nhiều màu
const medal = ['#ffffff', '#f1e4fd', '#6a1fa8'];
export function Rank({ index, style }) {
  const tm = useTheme();
  const [light, dark, ink0] = medal;
  const ink = tm.fg(ink0);
  return (
    <LinearGradient
      colors={[light, dark].map(tm.grad)}
      style={[{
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
        borderColor: tm.bg('#ffffffaa'),
      }, style]}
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
  const tm = useTheme();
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
        colors={['#eee2ff', '#ffeaf4'].map(tm.grad)}
        start={{ x: 0, y: 0 }}
        end={{ x: 1, y: 1 }}
        style={{ padding: 17, borderRadius: 22, flexDirection: 'row', alignItems: 'center', gap: 8 }}
      >
        <View style={{ flex: 1, gap: 8 }}>
          <Text style={{ fontSize: 19, fontWeight: '900', color: tm.fg('#552078') }}>Góc chữa lành</Text>
          <Text style={{ fontSize: 15, lineHeight: 22, color: tm.fg('#50395f') }}>
            {quotes[day % quotes.length]}
          </Text>
          <Text style={{ fontWeight: '700', color: tm.fg('#8500b4') }}>{actionLabel} ›</Text>
        </View>
        <Image
          source={require('../../assets/yomii.png')}
          resizeMode="contain"
          // Kích thước cố định: bản web tính sai chiều cao khi dùng width % kèm aspectRatio
          style={{ width: 88, height: 88 }}
        />
      </LinearGradient>
    </Pressable>
  );
}
