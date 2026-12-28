// Trợ lý AI trong trình đọc: tách câu thành từ để chạm chọn cụm cần giải nghĩa (AI4)

// Từng từ của câu, bỏ dấu câu dính hai đầu; giữ nguyên dấu tiếng Việt.
export function words(text) {
  return String(text || '').split(/\s+/)
    .map(w => w.replace(/^[^\p{L}\p{N}]+|[^\p{L}\p{N}]+$/gu, ''))
    .filter(Boolean);
}

// Chạm một từ: chưa chọn gì thì chọn từ đó; đang chọn một từ thì mở rộng thành cụm (tối đa 8 từ);
// chạm vào từ trong cụm đang chọn thì bỏ chọn.
export function pick(selection, index, max = 8) {
  if (!selection) return { start: index, end: index };
  const { start, end } = selection;
  if (index >= start && index <= end) return null;
  if (start === end) {
    const from = Math.min(start, index);
    const to = Math.max(start, index);
    return to - from < max ? { start: from, end: to } : { start: index, end: index };
  }
  return { start: index, end: index };
}

export function phrase(list, selection) {
  return selection ? list.slice(selection.start, selection.end + 1).join(' ') : '';
}

// Câu hỏi gợi ý cho người mới dùng
export const suggestions = ['Nhân vật chính là ai?', 'Chuyện gì vừa xảy ra ở chương này?', 'Vì sao nhân vật lại làm vậy?'];
