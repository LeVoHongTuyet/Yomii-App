// Server trả LocalDateTime giờ máy chủ, có thể tới 6 chữ số lẻ giây (Hermes không đọc được); cắt còn 3.
export function parseServerTime(value) {
  if (!value) return NaN;
  return Date.parse(String(value).replace(/(\.\d{3})\d+/, '$1'));
}

export function timeAgo(value, now = Date.now()) {
  const time = parseServerTime(value);
  if (!Number.isFinite(time)) return '';
  const minutes = Math.max(0, Math.floor((now - time) / 60000));
  if (minutes < 1) return 'Vừa xong';
  if (minutes < 60) return minutes + ' phút trước';
  if (minutes < 1440) return Math.floor(minutes / 60) + ' giờ trước';
  if (minutes < 43200) return Math.floor(minutes / 1440) + ' ngày trước';
  return new Date(time).toLocaleDateString('vi-VN');
}
