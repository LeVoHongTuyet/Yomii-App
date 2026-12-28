import assert from 'node:assert/strict';
import test from 'node:test';
import { phrase, pick, words } from '../src/services/aiAssist.js';

test('words bỏ dấu câu, giữ chữ có dấu', () => {
  assert.deepEqual(words('“Sưu thuế” đã đến, anh Dậu…'), ['Sưu', 'thuế', 'đã', 'đến', 'anh', 'Dậu']);
  assert.deepEqual(words(''), []);
});

test('pick chọn một từ rồi mở rộng thành cụm, chạm lại thì bỏ chọn', () => {
  let s = pick(null, 2);
  assert.deepEqual(s, { start: 2, end: 2 });
  s = pick(s, 0);
  assert.deepEqual(s, { start: 0, end: 2 });
  assert.equal(phrase(['a', 'b', 'c', 'd'], s), 'a b c');
  assert.equal(pick(s, 1), null);
  assert.deepEqual(pick(s, 3), { start: 3, end: 3 });
  // Cụm quá dài thì bắt đầu lại từ từ vừa chạm
  assert.deepEqual(pick({ start: 0, end: 0 }, 20), { start: 20, end: 20 });
});
