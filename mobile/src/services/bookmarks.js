// Đánh dấu chương được lưu chung với vị trí đọc, mỗi chương một khóa:
// yomii.reader.<người dùng>.<truyện>.<chương>
export function readerPrefix(userId) {
  return 'yomii.reader.' + encodeURIComponent(userId);
}

export function storyPrefix(userId, storyId) {
  return readerPrefix(userId) + '.' + storyId + '.';
}

// entries là các cặp [khóa, giá trị] đọc từ AsyncStorage. Trả về id chương (dạng chuỗi) đã đánh dấu.
export function markedChapters(entries) {
  const ids = new Set();
  for (const [, value] of entries) {
    try {
      const data = JSON.parse(value || '{}');
      if (data.marked && data.chapterId != null) ids.add(String(data.chapterId));
    } catch {
      // Bỏ qua bản lưu hỏng, không làm hỏng cả danh sách.
    }
  }
  return ids;
}
