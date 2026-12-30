import assert from 'node:assert/strict';
import test from 'node:test';

import { formatNumber, formatVnd, notificationTime, receiptTime } from '../src/services/wallet.js';

test('định dạng số xu và tiền kiểu Việt Nam', () => {
  assert.equal(formatNumber(50), '50');
  assert.equal(formatNumber(1400), '1.400');
  assert.equal(formatNumber(1234567), '1.234.567');
  assert.equal(formatVnd(500000), '500.000đ');
});

test('giờ trên phiếu giao dịch', () => {
  const d = new Date(2026, 11, 29, 9, 5);
  assert.equal(receiptTime(d.toISOString()), '09:05 · 29/12/2026');
  assert.equal(receiptTime('sai'), '');
});

test('giờ của thông báo tính từ hiện tại', () => {
  const now = new Date(2026, 11, 29, 12, 0);
  const ago = (min) => new Date(now - min * 60000).toISOString();
  assert.equal(notificationTime(ago(0), now), 'Vừa xong');
  assert.equal(notificationTime(ago(5), now), '5 phút trước');
  assert.equal(notificationTime(ago(180), now), '3 giờ trước');
  assert.equal(notificationTime(ago(24 * 60 + 5), now), 'Hôm qua');
  assert.equal(notificationTime(ago(3 * 24 * 60), now), '3 ngày trước');
  assert.equal(notificationTime(new Date(2026, 10, 2).toISOString(), now), '02/11/2026');
});
