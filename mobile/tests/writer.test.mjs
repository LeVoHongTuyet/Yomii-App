import assert from 'node:assert/strict';
import test from 'node:test';
import { contentLength, reviewBadge, storyProblems, toggleCategory, wordCount } from '../src/services/writer.js';

test('nhãn trạng thái duyệt, mặc định là Nháp', () => {
  assert.equal(reviewBadge('PENDING')[0], 'Chờ duyệt');
  assert.equal(reviewBadge('APPROVED')[0], 'Đã đăng');
  assert.equal(reviewBadge(null)[0], 'Nháp');
});

test('đếm ký tự và chữ giống server', () => {
  assert.equal(contentLength('  a\r\nb  '), 3);
  assert.equal(contentLength(null), 0);
  assert.equal(wordCount('Chị Dậu  bế con\nra đình'), 6);
  assert.equal(wordCount('   '), 0);
});

test('truyện thiếu gì thì chưa gửi duyệt được', () => {
  const chapters = [{ review: 'DRAFT', length: 120 }];
  assert.deepEqual(storyProblems({ description: '', categories: [] }, chapters).length, 3);
  const ok = storyProblems({ description: 'Mô tả', categories: [{ id: 1 }] }, [{ review: 'DRAFT', length: 400 }]);
  assert.deepEqual(ok, []);
  // Chương đã đăng không tính là chương mới để gửi
  assert.equal(storyProblems({ description: 'x', categories: [{ id: 1 }] }, [{ review: 'APPROVED', length: 900 }]).length, 1);
});

test('chọn tối đa 3 thể loại', () => {
  assert.deepEqual(toggleCategory([1, 2, 3], 4), [1, 2, 3]);
  assert.deepEqual(toggleCategory([1, 2], 2), [1]);
  assert.deepEqual(toggleCategory(undefined, 5), [5]);
});

test('hẹn giờ đăng: định dạng, kiểm tra và danh sách ngày', async () => {
  const { toLocalIso, parseLocal, formatPublishAt, scheduleDays, scheduleError, reviewBadge } = await import('../src/services/writer.js');
  const now = new Date(2026, 11, 29, 9, 0);
  const at = new Date(2026, 11, 30, 20, 0);
  assert.equal(toLocalIso(at), '2026-12-30T20:00:00');
  assert.equal(parseLocal('2026-12-30T20:00:00').getTime(), at.getTime());
  assert.equal(parseLocal('sai'), null);
  assert.equal(formatPublishAt('2026-12-30T20:00:00', now), '20:00 · ngày mai');
  assert.equal(formatPublishAt('2026-12-29T21:30:00', now), '21:30 · hôm nay');
  assert.equal(formatPublishAt('2027-01-02T08:05:00', now), '08:05 · T7 02/01');
  const days = scheduleDays(now, 3);
  assert.deepEqual(days.map((d) => d.label), ['Hôm nay', 'Ngày mai', 'T5 31/12']);
  assert.equal(days[2].key, '2026-12-31');
  assert.match(scheduleError(new Date(2026, 11, 29, 9, 5), now), /10 phút/);
  assert.match(scheduleError(new Date(2027, 2, 30), now), /60 ngày/);
  assert.equal(scheduleError(at, now), null);
  assert.equal(reviewBadge('SCHEDULED')[0], 'Hẹn giờ');
});

test('thống kê chương: tìm chương rơi người đọc nhiều nhất', async () => {
  const { biggestDrop } = await import('../src/services/writer.js');
  assert.equal(biggestDrop([]), null);
  assert.equal(biggestDrop([{ number: 1, keep: null }, { number: 2, keep: null }]), null);
  const worst = biggestDrop([{ number: 1, keep: 100 }, { number: 2, keep: 90 }, { number: 3, keep: 55 }, { number: 4, keep: 50 }]);
  assert.equal(worst.chapter.number, 3);
  assert.equal(worst.drop, 35);
});

test('truyện tranh: chương cần trang ảnh để gửi duyệt', async () => {
  const { chapterReady, storyProblems } = await import('../src/services/writer.js');
  assert.equal(chapterReady({ pages: 0, length: 999 }, true), false);
  assert.equal(chapterReady({ pages: 2 }, true), true);
  assert.equal(chapterReady({ length: 299 }, false), false);
  const comic = { type: 'COMIC', description: 'x', categories: [{ id: 1 }] };
  assert.deepEqual(storyProblems(comic, [{ review: 'DRAFT', pages: 0, length: 0 }]), ['Thêm ít nhất 1 chương có trang ảnh.']);
  assert.deepEqual(storyProblems(comic, [{ review: 'DRAFT', pages: 3, length: 0 }]), []);
});

test('cuộc thi viết: giai đoạn, giải thưởng, mốc thời gian', async () => {
  const { deadlineText, phaseInfo, placeLabel, prizeText } = await import('../src/services/contest.js');
  assert.equal(phaseInfo('OPEN').label, 'Đang nhận bài');
  assert.equal(phaseInfo('???').label, 'Sắp mở');
  assert.equal(prizeText({ prize1: 1000, prize2: 200, prize3: 0 }), 'Giải nhất 1.000 xu · Nhì 200 xu');
  assert.equal(prizeText({ prize1: 0, prize2: 0, prize3: 0 }), '');
  assert.equal(deadlineText({ phase: 'OPEN', endAt: '2026-12-31T20:05:00' }), 'Nhận bài tới 20:05 31/12');
  assert.equal(deadlineText({ phase: 'VOTING', voteEndAt: '2027-01-07T09:00' }), 'Bình chọn tới 09:00 07/01');
  assert.equal(placeLabel(2), 'Giải nhì');
  assert.equal(placeLabel(null), '');
});
