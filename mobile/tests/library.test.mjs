import assert from 'node:assert/strict';
import test from 'node:test';
import { addVisit, buildShelves, readingProgress, viewedBooks, visibleBooks, visitLabel } from '../src/services/library.js';
import { libraryChanges, mergeLibraryVisits, mergeReadingHistory } from '../src/services/librarySync.js';

test('sync keeps newer chapters and the maximum progress for the same chapter', () => {
  const remote = [
    { storyId: 1, id: 11, percent: 30, readAt: 40 },
    { storyId: 2, id: 21, percent: 10, readAt: 20 },
  ];
  const local = [
    { storyId: 1, id: 10, percent: 100, readAt: 30 },
    { storyId: 2, id: 21, percent: 50, readAt: 10 },
    { storyId: 3, id: 31, percent: 80 },
  ];
  assert.deepEqual(mergeReadingHistory(local, remote), [
    remote[0], { ...remote[1], percent: 50 }, local[2],
  ]);
});

test('clearing views on one device keeps old offline visits from reappearing', () => {
  const local = [{ storyId: 1, viewedAt: 20 }, { storyId: 2, viewedAt: 40, genre: 'Phiêu lưu' }];
  const remote = [{ storyId: 2, viewedAt: 50 }, { storyId: 3, viewedAt: 60 }];
  assert.deepEqual(mergeLibraryVisits(local, remote, 30), [
    { storyId: 3, viewedAt: 60, genre: undefined }, { storyId: 2, viewedAt: 50, genre: 'Phiêu lưu' },
  ]);
});

test('sync uploads local progress but skips known entries and cleared visits', () => {
  const cached = { storyId: 1, id: 11, percent: 30, readAt: 40 };
  const stale = { storyId: 2, id: 20, percent: 100, readAt: 20 };
  const legacy = { storyId: 3, id: 31, percent: 60 };
  assert.deepEqual(libraryChanges([cached, stale, legacy], [{ storyId: 4, viewedAt: 20 }], {
    history: [cached, { ...stale, id: 21, readAt: 30 }],
    visits: [],
    visitsClearedAt: 30,
  }), { history: [{ id: 31, percent: 60, readAt: 0 }], visits: [] });
});

const books = [
  { id: 3, title: 'Đêm hè', authorName: 'An', type: 'NOVEL', chapterIds: [21, 22, 23] },
  { id: 5, title: 'Bé lừa', authorName: 'Hà', type: 'COMIC', chapterIds: [55] },
  { id: 6, title: 'Nắng', type: 'NOVEL', chapterIds: [] },
];

test('chapter labels and completion use position even when chapter numbers have gaps', () => {
  const chapterIds = [21, 22, 23]; // Số chương lần lượt là 1, 2, 10.
  assert.deepEqual(readingProgress(chapterIds, { id: 23, number: 10, percent: 0 }), {
    position: 3, total: 3, done: false, progress: 66,
  });
  assert.equal(readingProgress(chapterIds, { id: 23, number: 10, percent: 100 }).done, true);
  assert.deepEqual(readingProgress([1, 10, 20], { id: 10, number: 10, percent: 100 }), {
    position: 2, total: 3, done: false, progress: 66,
  });
  assert.equal(readingProgress(chapterIds, { id: 99, number: 30, percent: 100 }).done, false);
});

test('progress follows visible chapter order even when numbers are skipped', () => {
  const [reading, liked, done] = buildShelves(books, [
    { storyId: 3, id: 22, number: 10, percent: 50 },
    { storyId: 5, id: 55, number: 1, percent: 100 },
  ], [{ storyId: 6 }, { storyId: 3 }, { storyId: 7 }]);
  assert.equal(reading.length, 1);
  assert.equal(reading[0].progress, 50);
  // Nhãn tủ truyện dùng vị trí trong danh sách chương, không dùng số chương.
  assert.deepEqual([reading[0].position, reading[0].total], [2, 3]);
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
