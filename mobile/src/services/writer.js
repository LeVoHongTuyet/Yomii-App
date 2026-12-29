// Nhãn và quy tắc cho khu tác giả (khớp WriterService ở backend)
export const MIN_SUBMIT_CHARS = 300;
export const MAX_CHAPTER_CHARS = 100000;
export const MAX_CATEGORIES = 3;
export const MIN_COMIC_PAGES = 1;
export const MAX_COMIC_PAGES = 200;
export const PAGES_PER_UPLOAD = 20;

// Chương đủ điều kiện gửi duyệt: truyện tranh cần trang ảnh, truyện chữ cần đủ số ký tự
export function chapterReady(chapter, comic) {
  return comic ? (chapter?.pages || 0) >= MIN_COMIC_PAGES : (chapter?.length || 0) >= MIN_SUBMIT_CHARS;
}

const LABELS = {
  DRAFT: ['Nháp', '#6b6472', '#f1edf3'],
  PENDING: ['Chờ duyệt', '#9a5b00', '#fff1d6'],
  APPROVED: ['Đã đăng', '#13805f', '#ddf7ee'],
  REJECTED: ['Bị trả lại', '#9f2340', '#fde4ea'],
  SCHEDULED: ['Hẹn giờ', '#1d4ed8', '#e0ebff'],
};

// [chữ, màu chữ, màu nền] của trạng thái duyệt
export function reviewBadge(review) {
  return LABELS[review] || LABELS.DRAFT;
}

// Số ký tự tính như server (bỏ khoảng trắng đầu cuối, xuống dòng Windows thành \n)
export function contentLength(text) {
  return (text || '').replace(/\r\n/g, '\n').trim().length;
}

export function wordCount(text) {
  const clean = (text || '').trim();
  return clean ? clean.split(/\s+/).length : 0;
}

// Truyện gửi duyệt được khi: chưa duyệt/chờ duyệt, có mô tả, có thể loại, có ít nhất 1 chương đủ dài chưa đăng
export function storyProblems(story, chapters) {
  if (!story) return ['Chưa có truyện.'];
  const problems = [];
  if (!story.description || !story.description.trim()) problems.push('Viết mô tả truyện.');
  if (!story.categories || story.categories.length === 0) problems.push('Chọn ít nhất 1 thể loại.');
  const comic = story.type === 'COMIC';
  const ready = (chapters || []).some((c) => c.review !== 'APPROVED' && chapterReady(c, comic));
  if (!ready) problems.push(comic ? 'Thêm ít nhất 1 chương có trang ảnh.' : `Viết ít nhất 1 chương dài từ ${MIN_SUBMIT_CHARS} ký tự.`);
  return problems;
}

// Chọn/bỏ thể loại, giữ tối đa MAX_CATEGORIES
export function toggleCategory(ids, id) {
  const list = ids || [];
  if (list.includes(id)) return list.filter((x) => x !== id);
  if (list.length >= MAX_CATEGORIES) return list;
  return [...list, id];
}

// ---------- Hẹn giờ đăng chương ----------
export const MIN_SCHEDULE_MINUTES = 10;
export const MAX_SCHEDULE_DAYS = 60;
const WEEKDAY = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];
const pad = (n) => String(n).padStart(2, '0');

// Giờ địa phương dạng 2026-12-30T20:00:00 để gửi máy chủ (máy chủ dùng giờ Việt Nam như máy)
export function toLocalIso(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`;
}

// "2026-12-30T20:00:00" → Date giờ địa phương
export function parseLocal(iso) {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso || '');
  if (!m) return null;
  return new Date(+m[1], +m[2] - 1, +m[3], +m[4], +m[5]);
}

// "20:00 · T4 30/12"
export function formatPublishAt(iso, now = new Date()) {
  const d = parseLocal(iso);
  if (!d) return '';
  const day = dayLabel(d, now);
  return `${pad(d.getHours())}:${pad(d.getMinutes())} · ${day}`;
}

function startOfDay(d) {
  return new Date(d.getFullYear(), d.getMonth(), d.getDate());
}

function dayLabel(d, now) {
  const diff = Math.round((startOfDay(d) - startOfDay(now)) / 86400000);
  if (diff === 0) return 'hôm nay';
  if (diff === 1) return 'ngày mai';
  return `${WEEKDAY[d.getDay()]} ${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
}

// Các ngày chọn được trong bảng hẹn giờ: hôm nay và count-1 ngày tiếp theo
export function scheduleDays(now = new Date(), count = 14) {
  return Array.from({ length: count }, (_, i) => {
    const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() + i);
    const label = i === 0 ? 'Hôm nay' : i === 1 ? 'Ngày mai' : `${WEEKDAY[d.getDay()]} ${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
    return { key: toLocalIso(d).slice(0, 10), date: d, label };
  });
}

// Lỗi của giờ hẹn (khớp máy chủ), null nếu hợp lệ
export function scheduleError(date, now = new Date()) {
  if (!date) return 'Chọn ngày giờ đăng.';
  if (date - now < MIN_SCHEDULE_MINUTES * 60000) return `Giờ đăng phải sau bây giờ ít nhất ${MIN_SCHEDULE_MINUTES} phút.`;
  if (date - now > MAX_SCHEDULE_DAYS * 86400000) return `Chỉ hẹn trước tối đa ${MAX_SCHEDULE_DAYS} ngày.`;
  return null;
}

// ---------- Thống kê theo chương ----------
// Chương làm rơi nhiều người đọc nhất so với chương trước (theo % giữ chân); null nếu chưa đủ dữ liệu
export function biggestDrop(stats) {
  let worst = null;
  for (let i = 1; i < (stats || []).length; i++) {
    const before = stats[i - 1].keep;
    const now = stats[i].keep;
    if (before == null || now == null) continue;
    const drop = before - now;
    if (drop > 0 && (!worst || drop > worst.drop)) worst = { chapter: stats[i], drop };
  }
  return worst;
}
