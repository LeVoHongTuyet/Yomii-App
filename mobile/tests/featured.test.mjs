import assert from 'node:assert/strict';
import test from 'node:test';
import { bannerStories } from '../src/services/featured.js';

const story = (id, coverImage = `/${id}.jpg`) => ({ id, coverImage });

test('banner ưu tiên truyện có ảnh đẹp theo thứ tự đã chọn', () => {
  const stories = [story(36), story(39), story(44), story(37), story(34)];
  assert.deepEqual(bannerStories(stories).map((s) => s.id), [39, 34, 37]);
});

test('thiếu truyện đã chọn thì lấy thêm truyện có ảnh bìa cho đủ 3', () => {
  const stories = [story(1, null), story(2), story(39), story(3)];
  assert.deepEqual(bannerStories(stories).map((s) => s.id), [39, 2, 3]);
});

test('không có truyện nào thì banner rỗng', () => {
  assert.deepEqual(bannerStories([]), []);
});
