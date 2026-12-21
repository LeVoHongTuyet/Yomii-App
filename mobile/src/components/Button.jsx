import { ActivityIndicator, Pressable, Text } from 'react-native';

export default function Button({ title, onPress, outline = false, busy = false }) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={title}
      accessibilityState={{ busy, disabled: busy }}
      onPress={onPress}
      disabled={busy}
      className={`min-h-[48px] items-center justify-center rounded-xl border border-primary py-3 active:opacity-70 ${outline ? 'bg-white' : 'bg-primary'}`}>
      {busy ? (
        <ActivityIndicator color={outline ? '#7c16e0' : '#fff'} />
      ) : (
        <Text className={`text-base font-semibold ${outline ? 'text-primary' : 'text-white'}`}>{title}</Text>
      )}
    </Pressable>
  );
}
