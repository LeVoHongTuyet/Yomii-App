import assert from 'node:assert/strict';
import test from 'node:test';
import { comicLayout, comicProgress, prepareComicPages } from '../src/services/comicPages.js';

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
