// Dữ liệu và hàm thuần cho đánh giá (GM2), xếp hạng (GM3), báo cáo (GM4), hộp thư (GM11)

export const REPORT_REASONS = {
  SPAM: 'Spam, quảng cáo',
  OFFENSIVE: 'Xúc phạm, thô tục',
  SPOILER: 'Tiết lộ nội dung truyện',
  COPYRIGHT: 'Vi phạm bản quyền',
  WRONG_INFO: 'Sai thông tin truyện',
  OTHER: 'Lý do khác',
};

export function reasonsFor(type) {
  const keys = type === 'COMMENT' || type === 'REVIEW'
    ? ['OFFENSIVE', 'SPAM', 'SPOILER', 'OTHER']
    : ['COPYRIGHT', 'OFFENSIVE', 'WRONG_INFO', 'SPAM', 'OTHER'];
  return keys.map(key => ({ key, label: REPORT_REASONS[key] }));
}

// 4.3 → [full, full, full, full, empty]; từ .5 trở lên tính nửa sao
export function starIcons(average, total = 5) {
  const value = Math.max(0, Math.min(total, Number(average) || 0));
  return Array.from({ length: total }, (_, i) => {
    if (value >= i + 0.75) return 'star';
    if (value >= i + 0.25) return 'star-half';
    return 'star-outline';
  });
}

export function ratingText(summary) {
  const { average, count } = summary || {};
  if (!count) return 'Chưa có đánh giá';
  return `${Number(average).toFixed(1).replace('.', ',')} · ${count} lượt đánh giá`;
}

export const RANK_METRICS = [
  { key: 'views', label: 'Xem nhiều', icon: 'eye-outline' },
  { key: 'favorites', label: 'Yêu thích', icon: 'heart-outline' },
  { key: 'rating', label: 'Đánh giá cao', icon: 'star-outline' },
];

export const RANK_PERIODS = [
  { key: 'day', label: 'Hôm nay' },
  { key: 'week', label: '7 ngày' },
  { key: 'month', label: '30 ngày' },
  { key: 'all', label: 'Mọi lúc' },
];

const compact = n => (n >= 1e6 ? (n / 1e6).toFixed(1).replace('.0', '') + 'Tr'
  : n >= 1e3 ? (n / 1e3).toFixed(1).replace('.0', '') + 'K' : String(Math.round(n)));

export function rankValue(metric, item) {
  if (metric === 'rating') return `${Number(item.value).toFixed(1).replace('.', ',')}★ · ${item.count} lượt`;
  if (metric === 'favorites') return `${compact(item.count)} lượt thích`;
  return `${compact(item.value)} lượt xem`;
}

export const NOTICE_ICONS = {
  CHAPTER: 'book-outline',
  PAYMENT: 'wallet-outline',
  WRITER: 'create-outline',
  COMMENT_HIDDEN: 'eye-off-outline',
  REPORT: 'flag-outline',
  ANNOUNCE: 'megaphone-outline',
  REPLY: 'chatbubble-ellipses-outline',
  AUTHOR: 'person-add-outline',
};

export function noticeIcon(kind) {
  return NOTICE_ICONS[kind] || 'notifications-outline';
}

// Chấm đỏ trên chuông: quá 99 thì hiện 99+
export function badgeText(unread) {
  const n = Number(unread) || 0;
  return n <= 0 ? '' : n > 99 ? '99+' : String(n);
}
