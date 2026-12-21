import assert from 'node:assert/strict';
import test from 'node:test';
import { parseResponse } from '../src/services/apiResponse.js';

const error = (status, text) => {
  try {
    parseResponse(status, text);
  } catch (e) {
    return e;
  }
  return assert.fail('phải báo lỗi');
};

test('successful responses are read, an empty one is allowed', () => {
  assert.deepEqual(parseResponse(200, '{"id":1}'), { id: 1 });
  assert.equal(parseResponse(204, ''), null);
});

test('the server message is shown when there is one', () => {
  const e = error(400, '{"message":"Email đã được dùng."}');
  assert.equal(e.message, 'Email đã được dùng.');
  assert.equal(e.status, 400);
});

test('empty, HTML and odd error bodies explain the HTTP status', () => {
  assert.match(error(413, '').message, /quá lớn/);
  assert.match(error(502, '<html>Bad Gateway</html>').message, /tạm ngưng/);
  assert.match(error(500, 'null').message, /mã 500/);
  assert.match(error(418, '{"message":{"a":1}}').message, /mã 418/);
  assert.equal(error(401, '').status, 401);
});

test('a non-JSON success page is an error, without a status', () => {
  const e = error(200, '<html>Đăng nhập Wi-Fi</html>');
  assert.match(e.message, /không đọc được/);
  assert.equal(e.status, undefined);
});
