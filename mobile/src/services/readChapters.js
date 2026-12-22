// Các chương đã đọc xong của một truyện (lưu trên máy) và tìm chương theo số hoặc tên.
const LIMIT = 2000;

export function addRead(ids, chapterId) {
  const id = String(chapterId);
  if (ids.includes(id)) return ids;
  return [...ids, id].slice(-LIMIT);
}

export function normalize(text) {
  return String(text ?? '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/gi, 'd')
    .toLowerCase()
    .trim();
}

// "12", "ch 12", "chương 12" tìm theo số chương; chữ khác tìm trong tên chương.
export function findChapters(chapters, query) {
  const text = normalize(query).replace(/\s+/g, ' ');
  if (!text) return chapters;
  const number = text.match(/^(?:chuong|ch\.?)?\s*(\d+)$/)?.[1];
  if (number) {
    const exact = chapters.filter(c => String(c.number) === number);
    const rest = chapters.filter(c => String(c.number) !== number && String(c.number).startsWith(number));
    return [...exact, ...rest];
  }
  return chapters.filter(c => normalize(c.title).includes(text) || normalize('chuong ' + c.number).includes(text));
}
