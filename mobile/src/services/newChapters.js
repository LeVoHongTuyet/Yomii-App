// Thông báo chương mới (F11): gom danh sách chương mới từ server thành thông báo, mỗi truyện một cái.
// Câu chữ giống thông báo đẩy của server (NewChapterService) để hai đường báo trông như nhau.

export const NOTIFY_CHANNEL = 'new-chapters';
// Mở app sau nhiều ngày thì chỉ báo vài truyện, tránh dồn cả loạt thông báo
export const MAX_LOCAL_NOTIFICATIONS = 3;

export function chapterLabel(chapter) {
  const title = (chapter.chapterTitle ?? '').trim();
  const number = chapter.chapterNumber == null ? '' : `Chương ${chapter.chapterNumber}`;
  if (!title) return number;
  if (!number || title.toLowerCase().startsWith('chương')) return title;
  return `${number} - ${title}`;
}

// items: [{ storyId, storyTitle, chapterId, chapterNumber, chapterTitle, publishedAt }]
export function groupNewChapters(items, limit = MAX_LOCAL_NOTIFICATIONS) {
  const stories = new Map();
  for (const item of items ?? []) {
    const group = stories.get(item.storyId) ?? { storyId: item.storyId, title: item.storyTitle, chapters: [] };
    group.chapters.push(item);
    stories.set(item.storyId, group);
  }
  return [...stories.values()]
    .map(({ storyId, title, chapters }) => {
      const latest = chapters.reduce((a, b) => ((b.chapterNumber ?? -1) > (a.chapterNumber ?? -1) ? b : a));
      const body = chapters.length === 1 ? chapterLabel(latest)
        : `${chapters.length} chương mới, mới nhất: ${chapterLabel(latest)}`;
      return { storyId, chapterId: latest.chapterId, title, body, at: Math.max(...chapters.map((c) => c.publishedAt ?? 0)) };
    })
    .sort((a, b) => b.at - a.at)
    .slice(0, limit);
}

// Mốc hỏi lần sau: chương mới nhất đã thấy, không lùi lại
export function nextSince(items, since) {
  return Math.max(since || 0, ...(items ?? []).map((item) => item.publishedAt ?? 0));
}

// Thông báo bấm vào thì mở trang truyện
export function routeForNotification(data) {
  const id = Number(data?.storyId);
  return Number.isInteger(id) && id > 0 ? `/story/${id}` : null;
}
