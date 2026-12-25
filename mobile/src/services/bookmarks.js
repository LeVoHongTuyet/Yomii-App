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

// GM17: lúc đổi dấu trang gần nhất (đánh dấu hoặc bỏ). Bản cũ chỉ có markedAt.
export function changedAt(data) {
  return Number(data?.changedAt || data?.markedAt || 0);
}

// Các dấu trang trên máy gửi lên server: cả bản đã bỏ (marked=false) để máy khác cũng bỏ theo.
export function bookmarkChanges(entries) {
  const items = [];
  for (const [, value] of entries) {
    try {
      const data = JSON.parse(value || '{}');
      if (data.storyId == null || data.chapterId == null || !changedAt(data)) continue;
      if (!data.marked && !data.changedAt) continue;
      items.push({
        storyId: Number(data.storyId), chapterId: Number(data.chapterId), marked: !!data.marked,
        note: data.marked ? data.note || '' : '', storyTitle: data.label?.story || null,
        chapterLabel: tidyLabel(data.label?.chapter) || null, changedAt: changedAt(data),
      });
    } catch {
      // Bỏ qua bản lưu hỏng.
    }
  }
  return items.sort((a, b) => b.changedAt - a.changedAt).slice(0, 500);
}

// Bản trên server mới hơn bản trên máy thì ghi đè; giữ vị trí đọc đã lưu trên máy.
// Trả về các cặp [khóa, giá trị] cần ghi.
export function applyServerBookmarks(prefixOf, entries, items) {
  const local = new Map(entries.map(([key, value]) => [key, value]));
  const writes = [];
  for (const item of items || []) {
    const key = prefixOf(item.storyId) + item.chapterId;
    let data = {};
    try {
      data = JSON.parse(local.get(key) || '{}') || {};
    } catch {
      data = {};
    }
    if (changedAt(data) >= item.changedAt) continue;
    writes.push([key, JSON.stringify({
      ...data, storyId: item.storyId, chapterId: item.chapterId, marked: item.marked,
      note: item.marked ? item.note || '' : '', markY: item.marked ? data.markY ?? null : null,
      markedAt: item.marked ? data.markedAt || item.changedAt : null, changedAt: item.changedAt,
      label: { story: item.storyTitle || data.label?.story || null, chapter: item.chapterLabel || data.label?.chapter || null },
    })]);
  }
  return writes;
}
