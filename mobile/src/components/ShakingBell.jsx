import Ionicons from '@expo/vector-icons/Ionicons';
import { useEffect, useState } from 'react';
import { AccessibilityInfo, Animated, Easing, View } from 'react-native';

import { useTheme } from '../hooks/useTheme';

// Chuông lắc qua lắc lại quanh móc treo phía trên, nghỉ một lúc rồi lắc tiếp.
// still: đứng yên (vd. khi đang mở mục đó). Máy bật "Giảm chuyển động" thì cũng đứng yên.
// dot: hiện chấm đỏ báo có thông báo chưa đọc
export default function ShakingBell({ still, dot, color, size = 26 }) {
  const [swing] = useState(() => new Animated.Value(0));
  const tm = useTheme();
  const [reduceMotion, setReduceMotion] = useState(false);

  useEffect(() => {
    AccessibilityInfo.isReduceMotionEnabled().then(setReduceMotion).catch(() => {});
    const sub = AccessibilityInfo.addEventListener('reduceMotionChanged', setReduceMotion);
    return () => sub.remove();
  }, []);

  useEffect(() => {
    swing.setValue(0);
    if (still || reduceMotion) return;
    const step = (to, duration) =>
      Animated.timing(swing, { toValue: to, duration, easing: Easing.inOut(Easing.quad), useNativeDriver: true });
    const loop = Animated.loop(
      Animated.sequence([
        step(1, 90),
        step(-1, 140),
        step(0.7, 130),
        step(-0.5, 120),
        step(0.25, 110),
        step(0, 100),
        Animated.delay(2200),
      ]),
    );
    loop.start();
    return () => loop.stop();
  }, [still, reduceMotion, swing]);

  const rotate = swing.interpolate({ inputRange: [-1, 1], outputRange: ['-18deg', '18deg'] });
  return (
    <Animated.View style={{ transformOrigin: 'top', transform: [{ rotate }] }}>
      <Ionicons name="notifications-outline" color={color} size={size} />
      {dot ? (
        <View
          style={{
            position: 'absolute',
            top: 1,
            right: 1,
            width: 11,
            height: 11,
            borderRadius: 6,
            backgroundColor: '#ff3b30',
            borderWidth: 2,
            borderColor: tm.bg('#f6f7fb'),
          }}
        />
      ) : null}
    </Animated.View>
  );
}
