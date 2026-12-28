import assert from 'node:assert/strict';
import test from 'node:test';
import {
  cleanCode,
  emailError,
  formatCountdown,
  maskEmail,
  newPasswordError,
  passwordStrength,
} from '../src/services/passwordReset.js';

test('kiểm tra email trước khi gửi mã', () => {
  assert.equal(emailError('  '), 'Vui lòng nhập email.');
  assert.equal(emailError('abc'), 'Email không hợp lệ.');
  assert.equal(emailError(' ban@email.com '), '');
});

test('che email khi hiện ở bước nhập mã', () => {
  assert.equal(maskEmail('reader@email.com'), 'r***@email.com');
  assert.equal(maskEmail('khongphaiemail'), 'khongphaiemail');
});

test('mã chỉ giữ 6 chữ số', () => {
  assert.equal(cleanCode('Mã của bạn: 123 456 789'), '123456');
  assert.equal(cleanCode('12a'), '12');
});

test('độ mạnh mật khẩu', () => {
  assert.equal(passwordStrength('').score, 0);
  assert.equal(passwordStrength('abc').label, 'Yếu');
  assert.equal(passwordStrength('abcdefgh').label, 'Yếu');
  assert.equal(passwordStrength('abcdefg1').label, 'Trung bình');
  assert.equal(passwordStrength('Abcdefg1').label, 'Khá');
  assert.equal(passwordStrength('Abcdefgh1234!').label, 'Mạnh');
});

test('mật khẩu mới cần đủ dài và khớp', () => {
  assert.equal(newPasswordError('short', 'short'), 'Mật khẩu cần ít nhất 8 ký tự.');
  assert.equal(newPasswordError('long-enough', 'long-enougH'), 'Mật khẩu nhập lại không khớp.');
  assert.equal(newPasswordError('long-enough', 'long-enough'), '');
});

test('đếm ngược dạng mm:ss', () => {
  assert.equal(formatCountdown(300), '05:00');
  assert.equal(formatCountdown(44.2), '00:45');
  assert.equal(formatCountdown(-3), '00:00');
});
