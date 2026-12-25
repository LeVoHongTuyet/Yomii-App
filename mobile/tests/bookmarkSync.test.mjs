import assert from 'node:assert/strict';
import test from 'node:test';
import { applyServerBookmarks, bookmarkChanges } from '../src/services/bookmarks.js';

const prefix = (storyId) => `yomii.reader.7.${storyId}.`;
const entry = (key, data) => [key, JSON.stringify(data)];

test('gửi dấu trang đang có và dấu đã bỏ, bỏ qua chương chỉ có vị trí đọc', () => {
  const items = bookmarkChanges([
    entry('a', { storyId: 1, chapterId: 10, marked: true, note: 'hay', markedAt: 100, label: { story: 'Rồng', chapter: 'Chương 1' } }),
    entry('b', { storyId: 1, chapterId: 11, marked: false, changedAt: 300 }),
    entry('c', { storyId: 1, chapterId: 12, y: 500 }),
    ['d', '{hỏng'],
  ]);
  assert.deepEqual(items.map((i) => [i.chapterId, i.marked, i.changedAt]), [[11, false, 300], [10, true, 100]]);
  assert.equal(items[1].note, 'hay');
  assert.equal(items[1].storyTitle, 'Rồng');
});

test('bản trên server mới hơn thì ghi đè, giữ vị trí đọc trên máy', () => {
  const local = [entry(prefix(1) + '10', { storyId: 1, chapterId: 10, marked: false, y: 420, changedAt: 50 })];
  const writes = applyServerBookmarks(prefix, local, [
    { storyId: 1, chapterId: 10, marked: true, note: 'đọc lại', storyTitle: 'Rồng', chapterLabel: 'Chương 1', changedAt: 200 },
    { storyId: 2, chapterId: 20, marked: true, note: '', storyTitle: null, chapterLabel: null, changedAt: 10 },
  ]);
  assert.equal(writes.length, 2);
  const [key, value] = writes[0];
  assert.equal(key, prefix(1) + '10');
  const data = JSON.parse(value);
  assert.equal(data.marked, true);
  assert.equal(data.y, 420);
  assert.equal(data.note, 'đọc lại');
  assert.equal(data.changedAt, 200);
  assert.equal(data.label.story, 'Rồng');
});

test('bản trên máy mới hơn thì giữ nguyên', () => {
  const local = [entry(prefix(1) + '10', { storyId: 1, chapterId: 10, marked: true, markedAt: 900 })];
  assert.deepEqual(applyServerBookmarks(prefix, local, [{ storyId: 1, chapterId: 10, marked: false, changedAt: 500 }]), []);
});
