import { router, useNavigation, usePreventRemove } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Alert } from 'react-native';

// Hỏi lại khi rời màn hình còn chỗ chưa lưu (nút quay lại, mũi tên, vuốt).
// Bấm Thoát: tắt chặn trước rồi mới thoát ở lần vẽ sau, nếu không lệnh thoát bị chặn lại và hộp hỏi hiện lặp mãi.
// Trả về leave(): thoát luôn không hỏi, dùng sau khi xóa xong.
export function useConfirmLeave(dirty, title, message) {
  const [leaving, setLeaving] = useState(null);
  const asking = useRef(false);
  const navigation = useNavigation();

  usePreventRemove(!leaving && dirty, ({ data }) => {
    if (asking.current) return;
    asking.current = true;
    Alert.alert(title, message, [
      { text: 'Ở lại', style: 'cancel', onPress: () => { asking.current = false; } },
      { text: 'Thoát không lưu', style: 'destructive', onPress: () => setLeaving({ action: data.action }) },
    ], { cancelable: true, onDismiss: () => { asking.current = false; } });
  });

  useEffect(() => {
    if (!leaving) return;
    if (leaving.action) navigation.dispatch(leaving.action);
    else router.back();
  }, [leaving, navigation]);

  return useCallback(() => setLeaving({ action: null }), []);
}
