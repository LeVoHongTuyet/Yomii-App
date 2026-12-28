// Định dạng hiển thị bình luận. Server trả giờ Việt Nam dạng "2026-12-27T20:41:05.123"
// (không có múi giờ), nên đọc thẳng từng phần thay vì new Date() để giờ không bị lệch theo máy.
export function commentTime(value) {
  const match = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(value || '');
  if (!match) return '';
  const [, year, month, day, hour, minute] = match;
  return `${day}/${month}/${year} ${hour}:${minute}`;
}

export function initials(comment) {
  const words = (comment.displayName || comment.username || '?').trim().split(/\s+/);
  const letters = words.length > 1 ? words[words.length - 2][0] + words[words.length - 1][0] : words[0].slice(0, 1);
  return letters.toUpperCase();
}

// Mỗi người một màu nền cố định cho ảnh đại diện chữ cái
const tones = [
  { bg: '#f7d9e6', fg: '#9b2c5e' },
  { bg: '#e3d3fb', fg: '#6a1fa8' },
  { bg: '#d8f0e4', fg: '#1a6b4c' },
  { bg: '#fdebc8', fg: '#8a5208' },
  { bg: '#d6e8fb', fg: '#1d5591' },
];

export function avatarTone(username = '') {
  let hash = 0;
  for (const char of username) hash = (hash * 31 + char.codePointAt(0)) >>> 0;
  return tones[hash % tones.length];
}

// Gộp trang mới vào danh sách đang có, bỏ bình luận trùng (khi có người vừa đăng làm lệch trang)
export function mergeComments(current, incoming) {
  const seen = new Set(current.map((c) => c.id));
  return [...current, ...incoming.filter((c) => !seen.has(c.id))];
}

// Cập nhật một bình luận trong danh sách (thích, thêm trả lời...)
export function patchComment(list, id, change) {
  return list.map((c) => (c.id === id ? { ...c, ...(typeof change === 'function' ? change(c) : change) } : c));
}
