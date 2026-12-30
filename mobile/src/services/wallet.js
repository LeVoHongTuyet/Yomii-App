// Định dạng số xu, tiền và giờ cho màn nạp xu, thông báo

// 1400 -> "1.400" (tự làm vì Intl của Hermes không chắc có tiếng Việt)
export function formatNumber(value) {
  return String(Math.round(Number(value) || 0)).replace(/\B(?=(\d{3})+(?!\d))/g, '.');
}

export const formatVnd = (value) => formatNumber(value) + 'đ';

const pad = (n) => String(n).padStart(2, '0');

// Server trả Instant (UTC, có Z); hiện theo giờ của máy
export function receiptTime(iso) {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '';
  return `${pad(d.getHours())}:${pad(d.getMinutes())} · ${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()}`;
}

export function notificationTime(iso, now = new Date()) {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '';
  const minutes = Math.floor((now - d) / 60000);
  if (minutes < 1) return 'Vừa xong';
  if (minutes < 60) return `${minutes} phút trước`;
  if (minutes < 24 * 60) return `${Math.floor(minutes / 60)} giờ trước`;
  const days = Math.floor(minutes / (24 * 60));
  if (days < 7) return days === 1 ? 'Hôm qua' : `${days} ngày trước`;
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()}`;
}
