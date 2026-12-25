import assert from 'node:assert/strict';
import test from 'node:test';

import { bundleLabel, canComplain, formatCoins, formatVnd, freeAtText, parseReturn, shortfall, signedCoins } from '../src/services/wallet.js';

test('định dạng tiền và xu kiểu Việt Nam', () => {
  assert.equal(formatVnd(50000), '50.000đ');
  assert.equal(formatVnd(1000000), '1.000.000đ');
  assert.equal(formatCoins(1080), '1.080');
  assert.equal(formatCoins(null), '0');
});

test('xu cộng trừ có dấu', () => {
  assert.equal(signedCoins(500), '+500');
  assert.equal(signedCoins(-30), '−30');
  assert.equal(signedCoins(0), '0');
});

test('đọc kết quả VNPay đưa về app', () => {
  assert.deepEqual(parseReturn('exp://127.0.0.1:8081/--/wallet/result?txnRef=YM123&status=SUCCESS'),
    { txnRef: 'YM123', status: 'SUCCESS' });
  assert.deepEqual(parseReturn('yomii://wallet/result?txnRef=YM9'), { txnRef: 'YM9', status: null });
  assert.equal(parseReturn('yomii://wallet/result'), null);
  assert.equal(parseReturn(undefined), null);
});

test('giờ mở miễn phí và số xu còn thiếu', () => {
  assert.equal(freeAtText('2026-12-25T20:05:00'), '20:05 25/12');
  assert.equal(freeAtText(null), '');
  assert.equal(shortfall(20, 30), 10);
  assert.equal(shortfall(50, 30), 0);
});

test('chỉ khiếu nại được giao dịch nạp xu chưa thành công', () => {
  assert.equal(canComplain({ type: 'TOPUP', status: 'FAILED', txnRef: 'YM1' }), true);
  assert.equal(canComplain({ type: 'TOPUP', status: 'PENDING', txnRef: 'YM1' }), true);
  assert.equal(canComplain({ type: 'TOPUP', status: 'SUCCESS', txnRef: 'YM1' }), false);
  assert.equal(canComplain({ type: 'UNLOCK', status: 'FAILED', txnRef: 'YM1' }), false);
  assert.equal(canComplain(null), false);
});

test('nhãn nút mở trọn bộ', () => {
  assert.equal(bundleLabel({ chapters: 5, price: 225, discount: 10 }), 'Mở trọn bộ 5 chương · 225 xu (-10%)');
  assert.equal(bundleLabel({ chapters: 1, price: 50, discount: 0 }), 'Mở trọn bộ 1 chương · 50 xu');
  assert.equal(bundleLabel({ chapters: 0 }), '');
});
