import { Alert } from 'react-native';
import { router } from 'expo-router';

// Máy chủ trả 403 kèm câu "xác minh email" khi tài khoản mới chưa xác minh mà muốn nhận xu, đăng truyện
export function needsEmailVerify(error) {
  return error?.status === 403 && /xác minh email/i.test(error?.message || '');
}

// Hiện hộp nhắc có nút mở màn xác minh; trả true nếu lỗi là do chưa xác minh
export function offerEmailVerify(error) {
  if (!needsEmailVerify(error)) return false;
  Alert.alert('Cần xác minh email', 'Xác minh email để nhận xu miễn phí và đăng truyện. Chỉ mất một phút.', [
    { text: 'Để sau', style: 'cancel' },
    { text: 'Xác minh ngay', onPress: () => router.push('/verify-email') },
  ]);
  return true;
}

// 6 chữ số, bỏ khoảng trắng người dùng lỡ dán vào
export function cleanCode(text) {
  return String(text || '').replace(/\D/g, '').slice(0, 6);
}
