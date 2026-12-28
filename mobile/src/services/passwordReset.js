// Các hàm thuần cho màn quên mật khẩu (tách riêng để viết test)

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function emailError(email) {
  const value = email.trim();
  if (!value) return 'Vui lòng nhập email.';
  if (!EMAIL.test(value)) return 'Email không hợp lệ.';
  return '';
}

// b***@email.com: chỉ hiện ký tự đầu của phần trước @
export function maskEmail(email) {
  const value = email.trim();
  const at = value.indexOf('@');
  if (at < 1) return value;
  return value[0] + '***' + value.slice(at);
}

// Chỉ giữ lại chữ số, tối đa 6 số (dán cả câu "Mã của bạn là 123 456" vẫn lấy đúng)
export function cleanCode(text) {
  return text.replace(/\D/g, '').slice(0, 6);
}

// 0: trống, 1: yếu, 2: trung bình, 3: khá, 4: mạnh
export function passwordStrength(password) {
  if (!password) return { score: 0, label: '' };
  let score = 0;
  if (password.length >= 8) score++;
  if (password.length >= 12) score++;
  if (/[a-z]/.test(password) && /[A-Z]/.test(password)) score++;
  if (/\d/.test(password)) score++;
  if (/[^A-Za-z0-9]/.test(password)) score++;
  if (password.length < 8) score = Math.min(score, 1);
  score = Math.max(1, Math.min(4, score));
  return { score, label: ['', 'Yếu', 'Trung bình', 'Khá', 'Mạnh'][score] };
}

export function newPasswordError(password, confirm) {
  if (password.length < 8) return 'Mật khẩu cần ít nhất 8 ký tự.';
  if (password !== confirm) return 'Mật khẩu nhập lại không khớp.';
  return '';
}

// 125 -> "02:05"
export function formatCountdown(seconds) {
  const s = Math.max(0, Math.ceil(seconds));
  return String(Math.floor(s / 60)).padStart(2, '0') + ':' + String(s % 60).padStart(2, '0');
}
