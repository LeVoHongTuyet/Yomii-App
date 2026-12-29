import { Ionicons } from '@expo/vector-icons';
import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';
import { Image, Pressable, View } from 'react-native';
import { c as tc } from '../hooks/useTheme';
import { MAX_COMIC_PAGES, PAGES_PER_UPLOAD } from '../services/writer';
import Text from './ThemedText';

const ink = '#3f0b52';
const purple = '#8200d9';

// Thu nhỏ ảnh trang truyện trước khi tải: rộng tối đa 1200px, JPEG
export async function shrinkPage(asset) {
  const context = ImageManipulator.manipulate(asset.uri);
  if (asset.width > 1200) context.resize({ width: 1200 });
  const rendered = await context.renderAsync();
  const saved = await rendered.saveAsync({ compress: 0.82, format: SaveFormat.JPEG });
  return { uri: saved.uri };
}

export async function pickPages(left) {
  const result = await ImagePicker.launchImageLibraryAsync({
    mediaTypes: ['images'], allowsMultipleSelection: true, selectionLimit: Math.min(PAGES_PER_UPLOAD, left), orderedSelection: true, quality: 1,
  });
  if (result.canceled) return [];
  return result.assets.slice(0, Math.min(PAGES_PER_UPLOAD, left));
}

function Small({ icon, label, onPress, disabled, danger }) {
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={label} disabled={disabled} onPress={onPress} hitSlop={4}
      style={{ width: 40, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center', backgroundColor: tc('#fff'), opacity: disabled ? 0.35 : 1 }}>
      <Ionicons name={icon} size={18} color={tc(danger ? '#9f2340' : ink)} />
    </Pressable>
  );
}

// Danh sách trang ảnh của chương truyện tranh: thêm, đổi thứ tự, xóa
export default function ComicPages({ pages, busy, locked, onAdd, onMove, onDelete }) {
  const left = MAX_COMIC_PAGES - pages.length;
  return (
    <View style={{ gap: 10 }}>
      <View style={{ flexDirection: 'row', alignItems: 'center' }}>
        <Text style={{ flex: 1, fontWeight: '900', fontSize: 16, color: tc(ink) }}>Trang ảnh ({pages.length})</Text>
        {!locked ? (
          <Pressable accessibilityRole="button" disabled={!!busy || left <= 0} onPress={onAdd}
            style={{ minHeight: 42, paddingHorizontal: 14, borderRadius: 21, flexDirection: 'row', gap: 6, alignItems: 'center',
              backgroundColor: tc('#f3e8ff'), opacity: busy || left <= 0 ? 0.5 : 1 }}>
            <Ionicons name="images-outline" size={18} color={tc(purple)} />
            <Text style={{ color: tc(purple), fontWeight: '900' }}>{busy === 'pages' ? 'Đang tải…' : 'Thêm trang'}</Text>
          </Pressable>
        ) : null}
      </View>
      <Text style={{ fontSize: 13, color: tc('#6b6472') }}>
        Chọn nhiều ảnh một lần (tối đa {PAGES_PER_UPLOAD}), theo thứ tự đọc từ trên xuống. Mỗi chương tối đa {MAX_COMIC_PAGES} trang.
      </Text>
      {pages.length === 0 ? (
        <View style={{ padding: 24, borderRadius: 14, borderWidth: 1, borderStyle: 'dashed', borderColor: tc('#d9c2e4'), alignItems: 'center', gap: 6 }}>
          <Ionicons name="image-outline" size={32} color={tc('#b577bf')} />
          <Text style={{ color: tc('#85627c') }}>Chưa có trang nào.</Text>
        </View>
      ) : null}
      {pages.map((p, i) => (
        <View key={p.id} style={{ flexDirection: 'row', alignItems: 'center', gap: 10, padding: 8, borderRadius: 14, backgroundColor: tc('#f6effa') }}>
          <Image source={{ uri: p.image }} accessibilityLabel={`Trang ${p.number}`} resizeMode="cover"
            style={{ width: 64, height: 92, borderRadius: 8, backgroundColor: tc('#e8d3ec') }} />
          <Text style={{ flex: 1, fontWeight: '800', color: tc(ink) }}>Trang {p.number}</Text>
          {!locked ? (
            <View style={{ flexDirection: 'row', gap: 6 }}>
              <Small icon="arrow-up" label={`Đưa trang ${p.number} lên`} disabled={!!busy || i === 0} onPress={() => onMove(p, 'up')} />
              <Small icon="arrow-down" label={`Đưa trang ${p.number} xuống`} disabled={!!busy || i === pages.length - 1} onPress={() => onMove(p, 'down')} />
              <Small danger icon="trash-outline" label={`Xóa trang ${p.number}`} disabled={!!busy} onPress={() => onDelete(p)} />
            </View>
          ) : null}
        </View>
      ))}
    </View>
  );
}
