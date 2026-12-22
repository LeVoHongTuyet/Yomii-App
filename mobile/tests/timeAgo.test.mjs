import test from 'node:test';
import assert from 'node:assert/strict';
import { parseServerTime, timeAgo } from '../src/services/timeAgo.js';

test('reads server times with microseconds', () => {
  assert.equal(parseServerTime('2026-12-22T08:55:15.729814'), Date.parse('2026-12-22T08:55:15.729'));
  assert.ok(Number.isNaN(parseServerTime(null)));
});

test('comment times read as minutes, hours, days ago', () => {
  const now = Date.parse('2026-12-22T10:00:00');
  assert.equal(timeAgo('2026-12-22T09:59:40.123456', now), 'Vừa xong');
  assert.equal(timeAgo('2026-12-22T09:15:00', now), '45 phút trước');
  assert.equal(timeAgo('2026-12-22T07:00:00', now), '3 giờ trước');
  assert.equal(timeAgo('2026-12-20T10:00:00', now), '2 ngày trước');
  assert.equal(timeAgo('2026-12-22T10:00:30', now), 'Vừa xong'); // đồng hồ máy lệch một chút
  assert.equal(timeAgo('không phải ngày', now), '');
});
