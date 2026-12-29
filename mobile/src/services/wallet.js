// Hàm thuần cho ví xu (TT1–TT4) và chương đọc sớm (TT3)
import { parseServerTime } from './timeAgo.js';

// 50000 → "50.000đ"
export function formatVnd(value) {
  return Math.round(Number(value) || 0).toLocaleString('vi-VN').replace(/,/g, '.') + 'đ';
}

// 1080 → "1.080"
export function formatCoins(value) {
  return Math.round(Number(value) || 0).toLocaleString('vi-VN').replace(/,/g, '.');
}

// Giờ chương đọc sớm tự mở miễn phí, vd. "20:00 25/12"
export function freeAtText(value) {
  const time = parseServerTime(value);
  if (!Number.isFinite(time)) return '';
  const d = new Date(time);
  const pad = (n) => String(n).padStart(2, '0');
  return `${pad(d.getHours())}:${pad(d.getMinutes())} ${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
}

export const TXN_TYPES = [
  { key: '', label: 'Tất cả' },
  { key: 'TOPUP', label: 'Nạp xu' },
  { key: 'UNLOCK', label: 'Mở khóa' },
  { key: 'CHECKIN', label: 'Điểm danh' },
  { key: 'MISSION', label: 'Nhiệm vụ' },
  { key: 'GIFT', label: 'Mã quà' },
  { key: 'VIP', label: 'Gói tháng' },
  { key: 'DONATE', label: 'Ủng hộ' },
  { key: 'WRITER', label: 'Thu nhập tác giả' },
  { key: 'CONTEST', label: 'Giải cuộc thi' },
  { key: 'ADJUST', label: 'Điều chỉnh' },
];

export const TXN_STATUS = {
  SUCCESS: { label: 'Thành công', color: '#1d7a4d' },
  PENDING: { label: 'Đang chờ', color: '#b54708' },
  FAILED: { label: 'Thất bại', color: '#b42318' },
  EXPIRED: { label: 'Hết hạn', color: '#6b6472' },
};

export function txnIcon(type) {
  return type === 'TOPUP' ? 'add-circle-outline' : type === 'UNLOCK' ? 'lock-open-outline'
    : type === 'CHECKIN' ? 'calendar-outline' : type === 'MISSION' ? 'trophy-outline'
    : type === 'GIFT' ? 'gift-outline' : type === 'VIP' ? 'diamond-outline'
    : type === 'DONATE' ? 'heart-outline' : type === 'WRITER' ? 'create-outline'
    : type === 'CONTEST' ? 'ribbon-outline' : 'swap-vertical-outline';
}

// GA16: nạp xu chưa thành công thì được báo lỗi (khiếu nại)
export function canComplain(txn) {
  return !!txn && (txn.type === 'TOPUP' || txn.type === 'VIP') && txn.status !== 'SUCCESS' && !!txn.txnRef;
}

// GM23: "Còn 12 ngày · đến 06/01/2027". Hết hạn hoặc chưa mua thì ''
export function vipLeft(until, now = Date.now()) {
  const time = parseServerTime(until);
  if (!Number.isFinite(time) || time <= now) return '';
  const days = Math.ceil((time - now) / 86400000);
  const d = new Date(time);
  const pad = (n) => String(n).padStart(2, '0');
  return `Còn ${days} ngày · đến ${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()}`;
}

// GM24: số xu ủng hộ hợp lệ (10–100.000, số nguyên)
export const DONATE_MIN = 10;
export const DONATE_MAX = 100000;
export function donateError(coins, balance) {
  const n = Number(coins);
  if (!Number.isInteger(n) || n < DONATE_MIN || n > DONATE_MAX) return `Nhập từ ${DONATE_MIN} đến ${formatCoins(DONATE_MAX)} xu.`;
  if (balance != null && Number.isFinite(Number(balance)) && n > Number(balance)) return `Ví chỉ còn ${formatCoins(balance)} xu.`;
  return '';
}

// GM13: chữ trên nút mở trọn bộ, vd. "Mở trọn bộ 5 chương · 225 xu (-10%)"
export function bundleLabel(quote) {
  if (!quote || !quote.chapters) return '';
  return `Mở trọn bộ ${quote.chapters} chương · ${formatCoins(quote.price)} xu` + (quote.discount ? ` (-${quote.discount}%)` : '');
}

// "+500" / "-30"
export function signedCoins(coins) {
  const n = Number(coins) || 0;
  return (n > 0 ? '+' : n < 0 ? '−' : '') + formatCoins(Math.abs(n));
}

// Đọc txnRef và trạng thái trong link VNPay đưa về app (exp://…/--/wallet/result?txnRef=…&status=…)
export function parseReturn(url) {
  if (typeof url !== 'string') return null;
  const query = url.split('?')[1];
  if (!query) return null;
  const params = {};
  for (const pair of query.split('#')[0].split('&')) {
    const [k, v = ''] = pair.split('=');
    try {
      params[decodeURIComponent(k)] = decodeURIComponent(v.replace(/\+/g, ' '));
    } catch {
      // bỏ qua phần lỗi mã hóa
    }
  }
  return params.txnRef ? { txnRef: params.txnRef, status: params.status || null } : null;
}

// Đủ xu mở chương chưa, thiếu bao nhiêu
export function shortfall(balance, price) {
  return Math.max(0, (Number(price) || 0) - (Number(balance) || 0));
}

// GA19: hệ số thưởng nhiệm vụ đang áp dụng (1 khi không có sự kiện)
export function missionBoost(missions) {
  let best = 1;
  for (const m of missions || []) {
    if (m?.baseCoins > 0 && m.coins > m.baseCoins) best = Math.max(best, Math.round(m.coins / m.baseCoins));
  }
  return best;
}
