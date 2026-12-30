import { useState } from 'react';
import { Animated } from 'react-native';

// Phần đầu trang (ảnh bìa, nền màu) giãn ra khi kéo quá đầu trang, giống trang chi tiết truyện.
// Gắn onScroll vào Animated.ScrollView/FlatList, rồi đặt stretch(chiều cao lớp nền) vào transform của lớp nền.
// Lớp nền nằm trong nội dung cuộn: dịch lên nửa phần kéo thêm và phóng to vừa đủ để mép trên luôn chạm đỉnh màn hình.
export function useStretchHeader() {
  const [scrollY] = useState(() => new Animated.Value(0));
  const onScroll = Animated.event([{ nativeEvent: { contentOffset: { y: scrollY } } }], { useNativeDriver: true });
  const stretch = (height) => [
    {
      translateY: scrollY.interpolate({
        inputRange: [-height, 0],
        outputRange: [-height / 2, 0],
        extrapolateRight: 'clamp',
      }),
    },
    { scale: scrollY.interpolate({ inputRange: [-height, 0], outputRange: [2, 1], extrapolateRight: 'clamp' }) },
  ];
  return { scrollY, onScroll, stretch };
}
