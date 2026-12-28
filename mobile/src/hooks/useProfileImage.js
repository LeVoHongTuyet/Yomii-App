import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';
import { useState } from 'react';
import { Alert } from 'react-native';

import { useAuth } from './useAuth';

// Đổi hoặc gỡ ảnh đại diện / ảnh bìa. busy là loại ảnh đang tải lên ('avatar' | 'cover' | null).
export function useProfileImage() {
  const { user, setProfileImage } = useAuth();
  const [busy, setBusy] = useState(null);

  async function pick(kind) {
    const result = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ['images'],
      allowsEditing: true,
      aspect: kind === 'avatar' ? [1, 1] : [16, 10],
      quality: 1,
    });
    if (result.canceled) return;
    save(kind, result.assets[0]);
  }

  async function save(kind, image) {
    setBusy(kind);
    try {
      // Ảnh từ điện thoại thường vài MB: thu nhỏ và nén JPEG để không vượt giới hạn 5 MB của server
      if (image) {
        const width = kind === 'avatar' ? 512 : 1440;
        const context = ImageManipulator.manipulate(image.uri);
        if (image.width > width) context.resize({ width });
        const rendered = await context.renderAsync();
        const small = await rendered.saveAsync({ compress: 0.8, format: SaveFormat.JPEG });
        image = { uri: small.uri, mimeType: 'image/jpeg', fileName: kind + '.jpg' };
      }
      await setProfileImage(kind, image);
    } catch (e) {
      Alert.alert(image ? 'Không tải được ảnh' : 'Không gỡ được ảnh', e.message);
    } finally {
      setBusy(null);
    }
  }

  // Chưa có ảnh thì mở thư viện luôn, có rồi thì hỏi đổi hay gỡ
  function choose(kind) {
    const label = kind === 'avatar' ? 'ảnh đại diện' : 'ảnh bìa';
    if (!user?.[kind]) return pick(kind);
    Alert.alert(kind === 'avatar' ? 'Ảnh đại diện' : 'Ảnh bìa', undefined, [
      { text: 'Chọn ảnh khác', onPress: () => pick(kind) },
      { text: 'Gỡ ' + label, style: 'destructive', onPress: () => save(kind, null) },
      { text: 'Hủy', style: 'cancel' },
    ]);
  }

  return { busy, choose };
}
