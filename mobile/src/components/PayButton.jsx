import Ionicons from '@expo/vector-icons/Ionicons';
import { useEffect, useState } from 'react';
import { Pressable, Text, View } from 'react-native';
import Animated, {
  Easing,
  interpolate,
  interpolateColor,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withDelay,
  withRepeat,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';

const SIZE = 56;
const PURPLE = '#7c1fe0';
const GREEN = '#22b573';

// Nút thanh toán: bấm thì thu lại thành vòng tròn quay, xong thì chuyển xanh và hiện dấu tích.
// phase: 'idle' | 'loading' | 'done'
export default function PayButton({ label, phase, onPress }) {
  const [width, setWidth] = useState(0);
  const reduce = useReducedMotion();
  const press = useSharedValue(1);
  const shrink = useSharedValue(0);
  const spin = useSharedValue(0);
  const success = useSharedValue(0);
  const tick = useSharedValue(0);

  useEffect(() => {
    if (phase === 'idle') {
      shrink.set(withTiming(0, { duration: 220 }));
      success.set(0);
      tick.set(0);
      spin.set(0);
      return;
    }
    shrink.set(withTiming(1, { duration: reduce ? 0 : 320, easing: Easing.out(Easing.cubic) }));
    if (phase === 'loading') {
      spin.set(withRepeat(withTiming(360, { duration: 750, easing: Easing.linear }), -1, false));
    } else {
      success.set(withTiming(1, { duration: reduce ? 0 : 260 }));
      tick.set(reduce ? 1 : withDelay(120, withSpring(1, { damping: 9, stiffness: 240 })));
      // Nảy nhẹ cả nút khi thành công
      press.set(reduce ? 1 : withSequence(withTiming(1.12, { duration: 140 }), withSpring(1, { damping: 7 })));
    }
  }, [phase, reduce, shrink, spin, success, tick, press]);

  const box = useAnimatedStyle(() => ({
    width: width ? interpolate(shrink.get(), [0, 1], [width, SIZE]) : '100%',
    backgroundColor: interpolateColor(success.get(), [0, 1], [PURPLE, GREEN]),
    transform: [{ scale: press.get() }],
  }));
  const text = useAnimatedStyle(() => ({ opacity: 1 - Math.min(1, shrink.get() * 2.5) }));
  const ring = useAnimatedStyle(() => ({
    opacity: shrink.get() * (1 - success.get()),
    transform: [{ rotate: `${spin.get()}deg` }],
  }));
  const check = useAnimatedStyle(() => ({ opacity: Math.min(1, tick.get() * 1.5), transform: [{ scale: tick.get() }] }));

  const busy = phase !== 'idle';
  return (
    <View onLayout={(e) => setWidth(e.nativeEvent.layout.width)} style={{ alignItems: 'center' }}>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={phase === 'done' ? 'Thanh toán thành công' : label}
        accessibilityState={{ busy, disabled: busy }}
        disabled={busy}
        onPressIn={() => press.set(withTiming(0.96, { duration: 90 }))}
        onPressOut={() => !busy && press.set(withSpring(1, { damping: 10, stiffness: 260 }))}
        onPress={onPress}
      >
        <Animated.View
          style={[
            {
              height: SIZE,
              borderRadius: SIZE / 2,
              alignItems: 'center',
              justifyContent: 'center',
              boxShadow: '0 8px 20px rgba(76,20,140,0.3)',
            },
            box,
          ]}
        >
          <Animated.View style={text}>
            <Text numberOfLines={1} style={{ color: 'white', fontSize: 16.5, fontWeight: '800' }}>
              {label}
            </Text>
          </Animated.View>
          <Animated.View
            style={[
              {
                position: 'absolute',
                width: 26,
                height: 26,
                borderRadius: 13,
                borderWidth: 3,
                borderColor: 'rgba(255,255,255,0.3)',
                borderTopColor: 'white',
              },
              ring,
            ]}
          />
          <Animated.View style={[{ position: 'absolute' }, check]}>
            <Ionicons name="checkmark-sharp" size={30} color="white" />
          </Animated.View>
        </Animated.View>
      </Pressable>
    </View>
  );
}
