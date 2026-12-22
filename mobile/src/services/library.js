export function readingProgress(chapterIds, entry) {
  const total = chapterIds.length;
  const index = chapterIds.indexOf(entry.id);
  const percent = Math.max(0, Math.min(100, entry.percent ?? 0));
  const done = index >= 0 && index === total - 1 && percent === 100;
  const progress = index < 0 ? 0 : Math.min(done ? 100 : 99, Math.floor((100 * index + percent) / total));
  return { position: index + 1, total, done, progress };
}

export function buildShelves(books, history, favorites) {
  const byId = new Map(books.map(book => [book.id, book]));
  const entries = new Map();
  const reading = [], finished = [];
  for (const entry of history) {
    const book = byId.get(entry.storyId);
    if (!book) continue;
    const { position, total, done, progress } = readingProgress(book.chapterIds, entry);
    const item = { ...book, progress, position, total, entry: position ? entry : null };
    entries.set(book.id, item);
    (done ? finished : reading).push(item);
  }
  const liked = favorites.map(({ storyId }) => entries.get(storyId) || byId.get(storyId)).filter(Boolean);
  return [reading, liked, finished];
}

function normalize(text) {
  return text.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd');
}

export function visibleBooks(books, query, type, sort) {
  const term = normalize(query.trim());
  const visible = books.filter(b => (!type || b.type === type)
    && normalize(b.title + ' ' + (b.authorName || '')).includes(term));
  if (sort === 1) visible.sort((a, b) => a.title.localeCompare(b.title, 'vi'));
  if (sort === 2) visible.sort((a, b) => (b.progress || 0) - (a.progress || 0));
  return visible;
}

export function addVisit(visits, storyId, genre, viewedAt) {
  return [{ storyId, genre, viewedAt }, ...visits.filter(v => v.storyId !== storyId)].slice(0, 20);
}

export function viewedBooks(books, visits, history) {
  const started = new Set(history.map(row => row.storyId));
  const available = new Map(books.map(book => [book.id, book]));
  return visits.filter(v => !started.has(v.storyId) && available.has(v.storyId))
    .map(v => ({ ...available.get(v.storyId), ...v }));
}

export function visitLabel(timestamp, now = new Date()) {
  const date = new Date(timestamp);
  const yesterday = new Date(now);
  yesterday.setDate(now.getDate() - 1);
  const pad = n => String(n).padStart(2, '0');
  const minutes = Math.floor((now - date) / 60000);
  if (date.toDateString() === now.toDateString()) {
    return { day: 'Hôm nay', time: minutes < 1 ? 'Vừa xong' :
      minutes < 60 ? minutes + ' phút trước' : Math.floor(minutes / 60) + ' giờ trước' };
  }
  return {
    day: date.toDateString() === yesterday.toDateString() ? 'Hôm qua' : date.toLocaleDateString('vi-VN'),
    time: pad(date.getHours()) + ':' + pad(date.getMinutes()),
  };
}
