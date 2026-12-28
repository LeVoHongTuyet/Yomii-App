// AI1: dòng gợi ý trên thẻ "Chuyện gì đã xảy ra?"
const DAY = 24 * 60 * 60 * 1000;

export function recapHint(readAt, now = Date.now()) {
  const days = readAt ? Math.floor((now - readAt) / DAY) : 0;
  if (days >= 7) return `Đã ${days} ngày bạn chưa đọc tiếp. Xem lại vài chương gần nhất nhé.`;
  return 'Nhắc lại vài chương gần nhất trước khi đọc tiếp.';
}

// Tách bản tóm tắt thành từng ý (AI viết dạng "- ý").
export function recapPoints(summary) {
  return String(summary || '').split('\n')
    .map(line => line.replace(/^\s*(?:[-*•]|\d+[.)])\s*/, '').replace(/\*\*/g, '').trim())
    .filter(Boolean);
}
