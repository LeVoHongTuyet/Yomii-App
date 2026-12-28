import assert from 'node:assert/strict';
import test from 'node:test';
import { recapHint, recapPoints } from '../src/services/recap.js';

const DAY = 24 * 60 * 60 * 1000;

test('recapHint nhắc số ngày khi bỏ dở lâu', () => {
  const now = 100 * DAY;
  assert.match(recapHint(now - 10 * DAY, now), /10 ngày/);
  assert.doesNotMatch(recapHint(now - 2 * DAY, now), /ngày/);
  assert.doesNotMatch(recapHint(undefined, now), /ngày/);
});

test('recapPoints tách từng ý, bỏ ký hiệu đầu dòng và markdown', () => {
  assert.deepEqual(recapPoints('- Ý một\n\n* **Ý hai**\n1. Ý ba\n• Ý bốn'), ['Ý một', 'Ý hai', 'Ý ba', 'Ý bốn']);
  assert.deepEqual(recapPoints(null), []);
});
