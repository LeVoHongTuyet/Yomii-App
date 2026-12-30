import Ionicons from '@expo/vector-icons/Ionicons';
import { LinearGradient } from 'expo-linear-gradient';
import { View } from 'react-native';

// Đồng xu vàng có ngôi sao, vẽ bằng View để sắc nét ở mọi cỡ
export function Coin({ size = 28, style }) {
  return (
    <LinearGradient
      colors={['#ffe68a', '#f7c33b', '#e09b1a']}
      start={{ x: 0.2, y: 0 }}
      end={{ x: 0.8, y: 1 }}
      style={[
        {
          width: size,
          height: size,
          borderRadius: size / 2,
          alignItems: 'center',
          justifyContent: 'center',
          borderWidth: Math.max(1, size * 0.06),
          borderColor: '#c98512',
        },
        style,
      ]}
    >
      <View
        style={{
          width: size * 0.7,
          height: size * 0.7,
          borderRadius: size,
          borderWidth: Math.max(1, size * 0.04),
          borderColor: 'rgba(201,133,18,0.55)',
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <Ionicons name="star" size={size * 0.42} color="#c98512" />
      </View>
    </LinearGradient>
  );
}

// Đống xu: gói càng lớn càng nhiều đồng
export function CoinPile({ count = 1, size = 24 }) {
  const spots = [
    [0, 0],
    [size * 0.55, size * 0.12],
    [size * 0.25, -size * 0.38],
    [size * 0.85, -size * 0.3],
  ].slice(0, count);
  return (
    <View style={{ width: size * 1.9, height: size * 1.45 }}>
      {spots.map(([x, y], i) => (
        <Coin key={i} size={size} style={{ position: 'absolute', left: x, bottom: -y + size * 0.05 }} />
      ))}
    </View>
  );
}
