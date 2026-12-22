import assert from 'node:assert/strict';
import test from 'node:test';
import { markedChapters, readerPrefix, storyPrefix } from '../src/services/bookmarks.js';

test('khóa theo người dùng và truyện', () => {
  assert.equal(readerPrefix('a b'), 'yomii.reader.a%20b');
  assert.equal(storyPrefix(7, 9), 'yomii.reader.7.9.');
  // Truyện 9 không được lẫn với truyện 90
  assert.ok(!'yomii.reader.7.90.1'.startsWith(storyPrefix(7, 9)));
});

test('chỉ lấy chương đã đánh dấu, bỏ qua bản lưu hỏng', () => {
  const ids = markedChapters([
    ['k1', JSON.stringify({ chapterId: 35, marked: true })],
    ['k2', JSON.stringify({ chapterId: 36, marked: false })],
    ['k3', '{hỏng'],
    ['k4', null],
    ['k5', JSON.stringify({ marked: true })],
  ]);
  assert.deepEqual([...ids], ['35']);
});
