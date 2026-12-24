import assert from 'node:assert/strict';
import test from 'node:test';
import { addChapter, downloadedStories, emptyIndex, formatBytes, imageExtension, isDownloaded, removeStory, totalBytes } from '../src/services/downloads.js';

const story = { id: 3, title: 'Tắt đèn', type: 'NOVEL', authorName: 'Ngô Tất Tố' };

test('thêm chương, đếm dung lượng, xếp chương theo số', () => {
  let index = emptyIndex();
  index = addChapter(index, story, { id: 12, number: 2, title: 'Hai' }, 3000, 200);
  index = addChapter(index, story, { id: 11, number: 1, title: 'Một' }, 2000, 100);
  index = addChapter(index, { id: 5, title: 'Truyện tranh', type: 'COMIC' }, { id: 50, number: 1 }, 5000, 50);
  assert.ok(isDownloaded(index, 3, 11));
  assert.ok(!isDownloaded(index, 3, 13));
  const list = downloadedStories(index);
  assert.deepEqual(list.map(s => s.id), [3, 5]);
  assert.deepEqual(list[0].chapters.map(c => c.id), [11, 12]);
  assert.equal(list[0].bytes, 5000);
  assert.equal(totalBytes(index), 10000);
  assert.deepEqual(downloadedStories(removeStory(index, 3)).map(s => s.id), [5]);
});

test('tải lại chương thì ghi đè, không cộng dồn', () => {
  let index = addChapter(emptyIndex(), story, { id: 11, number: 1 }, 2000);
  index = addChapter(index, story, { id: 11, number: 1 }, 2500);
  assert.equal(totalBytes(index), 2500);
});

test('định dạng dung lượng và đuôi ảnh', () => {
  assert.equal(formatBytes(512), '512 B');
  assert.equal(formatBytes(2048), '2 KB');
  assert.equal(formatBytes(5 * 1024 * 1024), '5 MB');
  assert.equal(formatBytes(1.5 * 1024 * 1024), '1.5 MB');
  assert.equal(imageExtension('http://x/a/B.PNG?v=2'), 'png');
  assert.equal(imageExtension('http://x/a/b'), 'jpg');
});

test('tên chương không lặp số', async () => {
  const { downloadLabel } = await import('../src/services/downloads.js');
  assert.equal(downloadLabel({ number: 1, title: 'Chương 1' }), 'Chương 1');
  assert.equal(downloadLabel({ number: 6, title: '6' }), 'Chương 6');
  assert.equal(downloadLabel({ number: 2, title: 'Ra đình' }), 'Chương 2 · Ra đình');
  assert.equal(downloadLabel({ number: 3, title: '' }), 'Chương 3');
});
