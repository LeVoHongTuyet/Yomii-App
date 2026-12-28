import test from 'node:test';
import assert from 'node:assert/strict';
import { listenEntry, listenKey, listenSummary, remainingMinutes, resumeTarget, shouldAutoNext } from '../src/services/listening.js';
import { badgeIcon, commenterLabel } from '../src/services/badges.js';

const rows = [{ start: 0, text: 'Câu một. ' }, { start: 9, text: 'Câu hai dài hơn. ' }, { start: 26, text: 'Hết.' }];
const chapter = { id: 7, storyId: 3, number: 2, title: 'Mưa', nextChapterId: 8 };

test('listen entry stores chapter, percent and next chapter', () => {
  const entry = listenEntry({ chapter, storyTitle: 'Truyện', rows, state: { index: 1, offset: 4, rate: 1.25 }, now: 1000 });
  assert.equal(listenKey(5), 'yomii.listen.5');
  assert.equal(listenKey(undefined), 'yomii.listen.guest');
  assert.deepEqual(entry, { chapterId: 7, storyId: 3, storyTitle: 'Truyện', number: 2, title: 'Mưa', nextChapterId: 8,
    percent: 43, rate: 1.25, at: 1000 });
  assert.equal(listenEntry({ chapter, rows, state: { index: 2, offset: 3, ended: true } }).percent, 100);
  assert.equal(listenEntry({ chapter, rows, state: { index: 2, offset: 3 } }).percent, 96);
  assert.equal(listenEntry({ chapter, rows: [{ start: 0, text: 'x'.repeat(1000) }], state: { index: 0, offset: 999 } }).percent, 99,
    'chưa xong thì không quá 99%');
  assert.equal(listenEntry({ chapter, rows: [], state: { index: 0, offset: 0 } }).percent, 0);
});

test('summary and resume target', () => {
  const at = Date.now() - 5 * 60000;
  assert.equal(listenSummary({ number: 2, percent: 43, at }), 'Chương 2 · đã nghe 43% · 5 phút trước');
  assert.equal(listenSummary({ number: 2, percent: 100, at }), 'Chương 2 · đã nghe hết · 5 phút trước');
  assert.equal(listenSummary(null), '');
  assert.deepEqual(resumeTarget({ chapterId: 7, nextChapterId: 8, percent: 43 }), { id: 7, listen: 'resume' });
  assert.deepEqual(resumeTarget({ chapterId: 7, nextChapterId: 8, percent: 100 }), { id: 8, listen: 'next' });
  assert.deepEqual(resumeTarget({ chapterId: 7, nextChapterId: null, percent: 100 }), { id: 7, listen: 'resume' });
  assert.equal(resumeTarget(null), null);
});

test('auto next only after a real chapter end without end-of-chapter timer', () => {
  assert.equal(shouldAutoNext({ ended: true, finished: true, stopAt: null }, chapter), true);
  assert.equal(shouldAutoNext({ ended: true, finished: true, stopAt: 15 }, chapter), true);
  assert.equal(shouldAutoNext({ ended: true, finished: true, stopAt: -1 }, chapter), false, 'hẹn tắt hết chương');
  assert.equal(shouldAutoNext({ ended: true, finished: false }, chapter), false, 'tua tới cuối');
  assert.equal(shouldAutoNext({ ended: true, finished: true }, { ...chapter, nextChapterId: null }), false);
  assert.equal(shouldAutoNext(null, chapter), false);
});

test('sleep timer carries remaining minutes', () => {
  assert.equal(remainingMinutes(1000 + 90000, 1000), 1.5);
  assert.equal(remainingMinutes(500, 1000), 0);
  assert.equal(remainingMinutes(undefined, 1000), 0);
});

test('badge helpers', () => {
  assert.equal(badgeIcon('ch100'), 'library');
  assert.equal(badgeIcon('unknown'), 'star');
  assert.equal(commenterLabel({ name: 'Lan', vip: true, badgeTitle: 'Mọt truyện' }), 'Lan, thành viên VIP, huy hiệu Mọt truyện');
  assert.equal(commenterLabel({ username: 'lan' }), 'lan');
});
