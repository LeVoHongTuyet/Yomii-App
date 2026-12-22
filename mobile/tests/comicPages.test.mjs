import assert from 'node:assert/strict';
import test from 'node:test';
import { comicLayout, comicProgress, comicTarget, prepareComicPages, visiblePage, withPlaceholders } from '../src/services/comicPages.js';

test('long chapters keep stable offsets using image dimensions and a fixed fallback', async () => {
  const pages = Array.from({ length: 36 }, (_, index) => index % 2
    ? { number: index + 1, imageUrl: String(index), width: 300, height: 900 }
    : { number: index + 1, imageUrl: String(index) });
  const measured = [];
  const prepared = await prepareComicPages(pages, async (url) => {
    measured.push(url);
    if (url === '0') throw new Error('404');
    return { width: 300, height: 600 };
  });
  const layout = comicLayout(prepared, 300);
  assert.equal(measured.length, 18);
  assert.deepEqual(layout.rows.slice(0, 3), [
    { index: 0, offset: 0, length: 450 },
    { index: 1, offset: 450, length: 900 },
    { index: 2, offset: 1350, length: 600 },
  ]);
  assert.deepEqual(comicLayout(prepared, 300), layout);
});

test('progress waits for the visible page and reaches 100 only with all pages loaded', () => {
  const layout = comicLayout([{ ratio: 1 }, { ratio: 1 }, { ratio: 1 }], 300);
  assert.equal(comicProgress(250, 300, layout, new Set([0])), 0);
  assert.equal(comicProgress(250, 300, layout, new Set([1])), 41);
  assert.equal(comicProgress(600, 300, layout, new Set([0, 2])), 99);
  assert.equal(comicProgress(600, 300, layout, new Set([0, 1, 2])), 100);
  const short = comicLayout([{ ratio: 1 }], 300);
  assert.equal(comicProgress(0, 400, short, new Set()), 0);
  assert.equal(comicProgress(0, 400, short, new Set([0])), 100);
});

test("opening a chapter loads 10 pages, reading page N loads up to page N + 9", () => {
  assert.equal(comicTarget(0, 0, 36), 10);
  assert.equal(comicTarget(10, 1, 36), 11); // đang xem trang 2 thì tải tới trang 11
  assert.equal(comicTarget(11, 0, 36), 11); // cuộn ngược không bỏ trang đã tải
  assert.equal(comicTarget(30, 33, 36), 36);
  assert.equal(comicTarget(0, 0, 4), 4);
  const layout = comicLayout([{ ratio: 1 }, { ratio: 1 }, { ratio: 1 }], 300);
  assert.equal(visiblePage(layout, 0, 300), 0);
  assert.equal(visiblePage(layout, 100, 300), 1);
  assert.equal(visiblePage(layout, 900, 300), 2);
});

test("progress counts pages that are not loaded yet", () => {
  const whole = comicLayout(withPlaceholders([{ ratio: 1 }, { ratio: 1 }], 4), 300);
  assert.equal(whole.rows.length, 4);
  assert.equal(whole.total, 600 + 2 * 450);
  assert.ok(comicProgress(300, 300, whole, new Set([0, 1])) < 50);
});
