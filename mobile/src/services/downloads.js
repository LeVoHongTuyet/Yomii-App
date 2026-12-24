// Hàm thuần cho chương đã tải về đọc offline (GM6). Chỉ mục lưu dạng:
// { stories: { [storyId]: { id, title, type, coverImage, authorName, chapters: { [chapterId]: { id, number, title, bytes, at } } } } }

export function emptyIndex() {
  return { stories: {} };
}

export function addChapter(index, story, chapter, bytes, at = Date.now()) {
  const stories = { ...(index?.stories || {}) };
  const current = stories[story.id] || { chapters: {} };
  stories[story.id] = {
    ...current,
    id: story.id, title: story.title, type: story.type, coverImage: story.coverImage ?? current.coverImage ?? null,
    authorName: story.authorName ?? current.authorName ?? null,
    chapters: { ...current.chapters, [chapter.id]: { id: chapter.id, number: chapter.number, title: chapter.title || '', bytes, at } },
  };
  return { stories };
}

export function removeStory(index, storyId) {
  const stories = { ...(index?.stories || {}) };
  delete stories[storyId];
  return { stories };
}

export function isDownloaded(index, storyId, chapterId) {
  return !!index?.stories?.[storyId]?.chapters?.[chapterId];
}

// Danh sách truyện đã tải, tải gần nhất trước; chương xếp theo số
export function downloadedStories(index) {
  return Object.values(index?.stories || {}).map(story => {
    const chapters = Object.values(story.chapters || {}).sort((a, b) => (a.number ?? 0) - (b.number ?? 0));
    return {
      ...story,
      chapters,
      bytes: chapters.reduce((sum, c) => sum + (c.bytes || 0), 0),
      at: Math.max(0, ...chapters.map(c => c.at || 0)),
    };
  }).filter(story => story.chapters.length).sort((a, b) => b.at - a.at);
}

export function totalBytes(index) {
  return downloadedStories(index).reduce((sum, s) => sum + s.bytes, 0);
}

export function formatBytes(bytes) {
  const n = Number(bytes) || 0;
  if (n < 1024) return n + ' B';
  if (n < 1024 * 1024) return (n / 1024).toFixed(0) + ' KB';
  if (n < 1024 * 1024 * 1024) return (n / 1024 / 1024).toFixed(1).replace('.0', '') + ' MB';
  return (n / 1024 / 1024 / 1024).toFixed(2) + ' GB';
}

// Đuôi tệp ảnh theo địa chỉ, mặc định jpg
export function imageExtension(url) {
  const match = String(url || '').split('?')[0].match(/\.(jpe?g|png|webp|gif|avif)$/i);
  return match ? match[1].toLowerCase() : 'jpg';
}

// Tên chương gọn: bỏ tiêu đề trùng số chương ("Chương 1 · Chương 1", "Chương 6 · 6")
export function downloadLabel(chapter) {
  const title = String(chapter.title ?? '').trim();
  const number = chapter.number == null ? '' : `Chương ${chapter.number}`;
  if (!title || title === String(chapter.number)) return number || 'Chương';
  if (!number || title.toLowerCase().startsWith('chương')) return title;
  return `${number} · ${title}`;
}
