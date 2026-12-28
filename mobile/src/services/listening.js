// GM26: nghe tiếp. Lưu chương đang nghe gần nhất để thẻ "Tiếp tục nghe" ở trang chủ mở lại đúng chỗ.
import { timeAgo } from './timeAgo.js';

export function listenKey(userId) {
  return `yomii.listen.${userId ?? 'guest'}`;
}

// rows: các câu của chương (sentences); state: trạng thái bộ đọc (index, offset, ended, rate)
export function listenEntry({ chapter, storyTitle, rows, state, now = Date.now() }) {
  const total = rows.length ? rows.at(-1).start + rows.at(-1).text.length : 0;
  const position = (rows[state.index]?.start || 0) + (state.offset || 0);
  return {
    chapterId: chapter.id,
    storyId: chapter.storyId,
    storyTitle: storyTitle || null,
    number: chapter.number,
    title: chapter.title || null,
    nextChapterId: chapter.nextChapterId ?? null,
    percent: state.ended ? 100 : total ? Math.min(99, Math.floor((position / total) * 100)) : 0,
    rate: state.rate || 1,
    at: now,
  };
}

// Dòng phụ trên thẻ, vd. "Chương 3 · đã nghe 42% · 5 phút trước"
export function listenSummary(entry) {
  if (!entry) return '';
  const done = entry.percent >= 100;
  const parts = [`Chương ${entry.number}`, done ? 'đã nghe hết' : `đã nghe ${entry.percent}%`];
  const ago = timeAgo(new Date(entry.at).toISOString());
  if (ago) parts.push(ago);
  return parts.join(' · ');
}

// Mở từ thẻ: nghe hết chương rồi thì sang chương sau (nếu có), không thì nghe tiếp chỗ cũ
export function resumeTarget(entry) {
  if (!entry) return null;
  if (entry.percent >= 100 && entry.nextChapterId) return { id: entry.nextChapterId, listen: 'next' };
  return { id: entry.chapterId, listen: 'resume' };
}

// Bộ đọc vừa đọc hết chương: có tự sang chương sau không.
// Hẹn giờ "hết chương hiện tại" (-1) thì dừng; tua tới cuối bằng thanh kéo cũng không tự chuyển.
export function shouldAutoNext(state, chapter) {
  return !!state?.ended && !!state.finished && state.stopAt !== -1 && !!chapter?.nextChapterId;
}

// Hẹn giờ tắt theo phút còn lại khi sang chương mới (giữ đúng giờ đã hẹn)
export function remainingMinutes(until, now = Date.now()) {
  const left = Number(until) - now;
  return Number.isFinite(left) && left > 0 ? left / 60000 : 0;
}
