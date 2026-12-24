import assert from 'node:assert/strict';
import test from 'node:test';
import { bookmarkList } from '../src/services/bookmarks.js';

test('dấu trang mới nhất trước, bỏ chương không đánh dấu và bản hỏng', () => {
  const list = bookmarkList([
    ['a', JSON.stringify({ storyId: 1, chapterId: 10, marked: true, markedAt: 100, note: 'cũ',
      label: { story: 'Tắt đèn', chapter: 'Chương 1 · Mở đầu' } })],
    ['b', JSON.stringify({ storyId: 2, chapterId: 20, marked: true, markedAt: 300 })],
    ['c', JSON.stringify({ storyId: 3, chapterId: 30, marked: false, markedAt: 500 })],
    ['d', '{hỏng'],
    ['e', JSON.stringify({ storyId: 4, chapterId: 40, marked: true })],
  ]);
  assert.deepEqual(list.map(b => b.key), ['b', 'a', 'e']);
  assert.equal(list[1].storyTitle, 'Tắt đèn');
  assert.equal(list[1].chapterLabel, 'Chương 1 · Mở đầu');
  assert.equal(list[1].note, 'cũ');
  assert.equal(list[0].storyTitle, 'Truyện #2');
});
