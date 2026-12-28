// GM19 + GM27: biểu tượng huy hiệu, dùng ở thẻ Thành tích và cạnh tên khi bình luận
export const BADGE_ICONS = {
  first: 'book', ch10: 'rocket', ch100: 'library', ch500: 'trophy',
  streak3: 'flame', streak7: 'flame', streak30: 'medal', comment10: 'chatbubbles',
};

export function badgeIcon(key) {
  return BADGE_ICONS[key] || 'star';
}

// Chữ đọc cho trình đọc màn hình cạnh tên người bình luận
export function commenterLabel(comment) {
  if (!comment) return '';
  const parts = [comment.name || comment.username];
  if (comment.vip) parts.push('thành viên VIP');
  if (comment.badgeTitle) parts.push('huy hiệu ' + comment.badgeTitle);
  return parts.join(', ');
}
