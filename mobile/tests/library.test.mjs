import assert from 'node:assert/strict';
import test from 'node:test';
import { buildShelves, visibleBooks } from '../src/services/library.js';

const books = [
  { id: 3, title: 'Đêm hè', authorName: 'An', type: 'NOVEL', chapterIds: [21, 22, 23] },
  { id: 5, title: 'Bé lừa', authorName: 'Hà', type: 'COMIC', chapterIds: [55] },
  { id: 6, title: 'Nắng', type: 'NOVEL', chapterIds: [] },
];

test('progress follows visible chapter order even when numbers are skipped', () => {
  const [reading, liked, done] = buildShelves(books, [
    { storyId: 3, id: 22, number: 10, percent: 50 },
    { storyId: 5, id: 55, number: 1, percent: 100 },
  ], [{ storyId: 6 }, { storyId: 3 }, { storyId: 7 }]);
  assert.equal(reading.length, 1);
  assert.equal(reading[0].progress, 50);
  assert.deepEqual(liked.map(item => item.id), [6, 3]);
  assert.equal(liked[1].progress, 50);
  assert.equal(done[0].progress, 100);
  assert.equal(done[0].id, 5);
});

test('hidden chapters do not open, a new chapter moves a book back to reading', () => {
  const [reading, , done] = buildShelves(books, [
    { storyId: 3, id: 22, percent: 100 },
    { storyId: 5, id: 54, percent: 100 },
    { storyId: 99, id: 900, percent: 100 },
  ], []);
  assert.equal(reading.length, 2);
  assert.equal(reading[0].progress, 66);
  assert.equal(reading[1].entry, null);
  assert.equal(done.length, 0);
});

test('filter by Vietnamese title, author and format, sort without mutating history', () => {
  assert.equal(visibleBooks(books, 'DEM HE', 'NOVEL', 0)[0].id, 3);
  assert.equal(visibleBooks(books, 'ha', 'COMIC', 0)[0].id, 5);
  assert.equal(visibleBooks(books, 'dem', 'COMIC', 0).length, 0);
  assert.equal(visibleBooks(books, '', '', 1)[0].id, 5);
  assert.equal(books[0].id, 3);
  assert.equal(visibleBooks([{progress: 40}, {progress: 80}], '', '', 2)[0].progress, 80);
});

import { addVisit, viewedBooks, visitLabel } from '../src/services/library.js';

test('repeat visits move to front, exclude read and unavailable stories', () => {
  const visits = addVisit([{storyId: 5}, {storyId: 3}, {storyId: 7}, {storyId: 6}], 3, 'Kỳ ảo', 100);
  assert.deepEqual(visits.map(v => v.storyId), [3, 5, 7, 6]);
  const rows = viewedBooks(books, visits, [{storyId: 5, percent: 0}]);
  assert.deepEqual(rows.map(r => r.id), [3, 6]);
  assert.equal(rows[0].viewedAt, 100);
});

test('visit labels follow local midnight across years', () => {
  const now = new Date(2026, 0, 1, 0, 8);
  assert.deepEqual(visitLabel(now - 300000, now), {day: 'Hôm nay', time: '5 phút trước'});
  assert.deepEqual(visitLabel(now - 600000, now), {day: 'Hôm qua', time: '23:58'});
});
