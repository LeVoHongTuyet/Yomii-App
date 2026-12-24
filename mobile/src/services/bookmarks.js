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

// GM5: danh sách dấu trang từ các cặp [khóa, giá trị]; mới đánh dấu trước, bản cũ chưa có giờ thì xếp cuối.
export function bookmarkList(entries) {
  const list = [];
  for (const [key, value] of entries) {
    try {
      const data = JSON.parse(value || '{}');
      if (!data.marked || data.chapterId == null) continue;
      list.push({
        key,
        storyId: data.storyId,
        chapterId: data.chapterId,
        note: data.note || '',
        markedAt: data.markedAt || 0,
        storyTitle: data.label?.story || 'Truyện #' + data.storyId,
        chapterLabel: tidyLabel(data.label?.chapter) || 'Chương đã đánh dấu',
      });
    } catch {
      // Bỏ qua bản lưu hỏng.
    }
  }
  return list.sort((a, b) => b.markedAt - a.markedAt);
}

// "Chương 2 · Chương 2" (nhãn lưu từ bản cũ) thành "Chương 2"
function tidyLabel(label) {
  if (!label) return label;
  const [head, ...rest] = String(label).split(' · ');
  const tail = rest.join(' · ');
  return tail && (tail === head || head === 'Chương ' + tail) ? head : label;
}
