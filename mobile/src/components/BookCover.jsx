import { LinearGradient } from 'expo-linear-gradient';
import Ionicons from '@expo/vector-icons/Ionicons';
import { StyleSheet, Text, View } from 'react-native';
import { Cover } from './ReadingRow';
import { useTheme, useThemed } from '../hooks/useTheme';

// Vải bọc gáy và bìa sau màu tím oải hương: tối ở mép cong, sáng ở giữa
const cloth = ['#52358f', '#8c6ad0', '#a98be0', '#9172d2', '#7656ba'];
const backBoard = '#5b3e98';
// Mép giấy nhiều lớp: các dải kem đậm nhạt xen nhau trông như từng tập trang
const paper = ['#fdf9f1', '#e6d8bf', '#faf4e8', '#e2d3b8', '#fbf6ec', '#e5d7be', '#f9f2e5', '#dccdb1'];

// Bìa truyện hình cuốn sách bìa cứng kiểu gáy vải: vải tím bọc gáy và lấn sang mặt bìa, rãnh bản lề lõm
// ngay cạnh, khối trang nhiều lớp lộ ở mép phải và mép dưới, bìa sau dày hơn một chút, bóng đổ xuống mặt kệ.
// badge: phần đè lên góc trên (vd. huy hiệu TOP 1).
export default function BookCover({ story, badge }) {
  const s = useThemed(sBase);
  return (
    <View style={s.wrap}>
      {/* Bóng đổ: một lớp rộng mờ và một lớp sát chân sách đậm hơn */}
      <View style={s.castShadow} />
      <View style={s.contactShadow} />
      <View style={s.back} />
      {/* Khối trang: mép phải và mép dưới */}
      <LinearGradient colors={paper} start={{ x: 0, y: 0 }} end={{ x: 1, y: 0 }} style={s.pagesRight} />
      {/* Bìa dày hơn trang nên đổ bóng mỏng lên mép giấy */}
      <LinearGradient colors={['#2a124040', '#2a124000']} start={{ x: 0, y: 0 }} end={{ x: 1, y: 0 }} style={s.pagesRightShade} />
      <LinearGradient colors={paper} start={{ x: 0, y: 0 }} end={{ x: 0, y: 1 }} style={s.pagesBottom} />
      <LinearGradient colors={['#2a124040', '#2a124000']} style={s.pagesBottomShade} />
      <View style={s.cover}>
        <Cover story={story} style={StyleSheet.absoluteFill} />
        {/* Vải gáy lấn sang mặt bìa, có bóng mỏng đổ lên phần giấy bìa */}
        <LinearGradient colors={cloth} locations={[0, 0.22, 0.45, 0.75, 1]} start={{ x: 0, y: 0 }} end={{ x: 1, y: 0 }}
          style={s.cloth} />
        <View style={s.clothShine} />
        <View style={s.clothSeam} />
        <LinearGradient colors={['#00000040', '#00000000']} start={{ x: 0, y: 0 }} end={{ x: 1, y: 0 }}
          style={s.clothShadow} />
        {/* Rãnh bản lề: vệt lõm tối rồi gờ sáng */}
        <LinearGradient colors={['#00000000', '#00000038', '#00000012', '#ffffff59', '#00000000']}
          locations={[0, 0.3, 0.5, 0.72, 1]}
          start={{ x: 0, y: 0 }} end={{ x: 1, y: 0 }} style={s.hinge} />
        {/* Vệt phản chiếu chéo trên lớp phủ bóng của bìa */}
        <LinearGradient colors={['#ffffff00', '#ffffff24', '#ffffff00']} locations={[0.18, 0.3, 0.42]}
          start={{ x: 0, y: 0 }} end={{ x: 1, y: 0.7 }} style={StyleSheet.absoluteFill} />
        {/* Ánh sáng: bóng láng chéo từ góc trên trái, tối nhẹ về góc dưới phải */}
        <LinearGradient colors={['#ffffff30', '#ffffff00', '#00000000', '#0000001f']} locations={[0, 0.4, 0.7, 1]}
          start={{ x: 0, y: 0 }} end={{ x: 1, y: 1 }} style={StyleSheet.absoluteFill} />
        {/* Gờ bìa cứng: viền sáng mảnh ở mép trên và một viền tối mảnh bao quanh */}
        <View pointerEvents="none" style={s.topEdge} />
        <View pointerEvents="none" style={s.edge} />
      </View>
      {badge}
    </View>
  );
}

// Tên truyện và một dòng phụ (lượt xem, thể loại) dưới bìa, chiều cao cố định để các cuốn thẳng hàng
export function BookCaption({ title, meta, icon }) {
  const tm = useTheme();
  const s = useThemed(sBase);
  return (
    <View style={s.caption}>
      <Text numberOfLines={2} style={s.title}>{title}</Text>
      <View style={s.metaRow}>
        {icon ? <Ionicons name={icon} size={12} color={tm.fg('#8a7593')} /> : null}
        <Text numberOfLines={1} style={s.meta}>{meta}</Text>
      </View>
    </View>
  );
}

// Sách thật có góc bo rất nhỏ: gáy gần như vuông, mép ngoài hơi tròn
const corners = { borderTopLeftRadius: 2, borderBottomLeftRadius: 2, borderTopRightRadius: 5, borderBottomRightRadius: 5 };

const sBase = StyleSheet.create({
  caption: { paddingHorizontal: 2, gap: 3 },
  title: { color: '#2d0f45', fontSize: 13.5, lineHeight: 17, fontWeight: '800', minHeight: 34 },
  metaRow: { flexDirection: 'row', alignItems: 'center', gap: 4 },
  meta: { color: '#8a7593', fontSize: 12, flexShrink: 1 },
  wrap: { width: '100%', aspectRatio: 0.72, marginTop: 10, marginBottom: 14, paddingRight: 8, paddingBottom: 6 },
  castShadow: { position: 'absolute', left: '6%', right: -2, bottom: -6, height: 14, borderRadius: 40,
    backgroundColor: '#2a124012' },
  contactShadow: { position: 'absolute', left: '4%', right: 2, bottom: -2, height: 5, borderRadius: 10,
    backgroundColor: '#2a124026' },
  // Bìa sau ló ra quanh khối trang
  back: { position: 'absolute', left: 3, top: 4, right: 0, bottom: 0, backgroundColor: backBoard, ...corners },
  pagesRight: { position: 'absolute', top: 3, bottom: 2, right: 1.5, width: 9,
    borderTopRightRadius: 3, borderBottomRightRadius: 3 },
  pagesRightShade: { position: 'absolute', top: 3, bottom: 2, right: 6.5, width: 4 },
  pagesBottomShade: { position: 'absolute', left: 4, right: 3, bottom: 5.5, height: 3 },
  pagesBottom: { position: 'absolute', left: 4, right: 3, bottom: 1.5, height: 6, borderBottomLeftRadius: 1 },
  cover: {
    flex: 1, overflow: 'hidden', backgroundColor: '#efe6f6', ...corners,
    shadowColor: '#2a1240', shadowOpacity: 0.3, shadowRadius: 3, shadowOffset: { width: 1, height: 2 },
    elevation: 4,
  },
  cloth: { position: 'absolute', left: 0, top: 0, bottom: 0, width: '11%' },
  clothShadow: { position: 'absolute', left: '11%', top: 0, bottom: 0, width: 4 },
  // Đường mép vải gấp sang bìa
  clothSeam: { position: 'absolute', left: '11%', top: 0, bottom: 0, width: 1, backgroundColor: '#3d226f80' },
  // Vệt sáng dọc theo gáy cong
  clothShine: { position: 'absolute', left: '4%', top: 0, bottom: 0, width: 1.5, backgroundColor: '#ffffff40' },
  hinge: { position: 'absolute', left: '12.5%', top: 0, bottom: 0, width: 7 },
  topEdge: { position: 'absolute', left: 0, right: 0, top: 0, height: StyleSheet.hairlineWidth * 2,
    backgroundColor: '#ffffff66' },
  edge: { ...StyleSheet.absoluteFillObject, ...corners, borderWidth: StyleSheet.hairlineWidth, borderColor: '#00000030' },
});
