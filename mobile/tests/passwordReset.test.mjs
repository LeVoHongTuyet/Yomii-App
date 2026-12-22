import test from 'node:test';
import assert from 'node:assert/strict';
import { checkResetCode, checkResetEmail } from '../src/services/passwordReset.js';

test('email is trimmed, lowercased and checked', () => {
  assert.equal(checkResetEmail('  Reader@Example.COM '), 'reader@example.com');
  assert.throws(() => checkResetEmail(''), /nhập email/);
  assert.throws(() => checkResetEmail('reader@'), /không hợp lệ/);
});

test('code needs six digits and the two new passwords must match', () => {
  assert.doesNotThrow(() => checkResetCode(' 012345 ', 'new-pass-1', 'new-pass-1'));
  assert.throws(() => checkResetCode('12345', 'new-pass-1', 'new-pass-1'), /6 số/);
  assert.throws(() => checkResetCode('123456', 'short', 'short'), /ít nhất 8/);
  assert.throws(() => checkResetCode('123456', 'new-pass-1', 'new-pass-2'), /chưa khớp/);
  assert.throws(() => checkResetCode('123456', 'ệ'.repeat(30), 'ệ'.repeat(30)), /quá dài/);
});
