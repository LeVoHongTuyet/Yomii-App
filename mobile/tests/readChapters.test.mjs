import test from 'node:test';
import assert from 'node:assert/strict';
import { addRead, findChapters } from '../src/services/readChapters.js';

const chapters = [
  { id: 1, number: 1, title: 'Thuốc Thần Kỳ' },
  { id: 2, number: 2, title: 'Đêm Trăng' },
  { id: 12, number: 12, title: 'Cuộc Tấn Công' },
  { id: 21, number: 21, title: null },
  { id: 120, number: 120, title: 'Trở về' },
];
const numbers = (list) => list.map(c => c.number);

test('read chapters are stored once, as strings', () => {
  const ids = addRead(addRead([], 5), '5');
  assert.deepEqual(ids, ['5']);
  assert.equal(addRead(ids, 5), ids);
  assert.deepEqual(addRead(ids, 7), ['5', '7']);
});

test('a number finds that chapter first, then chapters starting with it', () => {
  assert.deepEqual(numbers(findChapters(chapters, '12')), [12, 120]);
  assert.deepEqual(numbers(findChapters(chapters, 'chương 2')), [2, 21]);
  assert.deepEqual(numbers(findChapters(chapters, 'Ch 21')), [21]);
});

test('words search titles without accents', () => {
  assert.deepEqual(numbers(findChapters(chapters, 'dem trang')), [2]);
  assert.deepEqual(numbers(findChapters(chapters, 'TẤN')), [12]);
  assert.deepEqual(findChapters(chapters, '  '), chapters);
  assert.deepEqual(findChapters(chapters, 'không có'), []);
});
