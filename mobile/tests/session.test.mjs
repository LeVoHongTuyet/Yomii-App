import assert from 'node:assert/strict';
import test from 'node:test';
import { checkSession, parseProfile } from '../src/services/session.js';

const fail = (message, status) => async () => { throw Object.assign(new Error(message), { status }); };

test('only a 401 ends the session, an unreachable or broken server keeps it', async () => {
  assert.deepEqual(await checkSession(async token => ({ id: token }), 'abc'), { status: 'valid', user: { id: 'abc' } });
  assert.deepEqual(await checkSession(fail('Hết hạn', 401), 'abc'), { status: 'expired' });
  assert.deepEqual(await checkSession(fail('Mất mạng'), 'abc'), { status: 'unreachable', error: 'Mất mạng' });
  assert.equal((await checkSession(fail('Lỗi', 503), 'abc')).status, 'unreachable');
});

test('missing or damaged saved profile is ignored', () => {
  assert.deepEqual(parseProfile('{"id":"1","username":"an"}'), { id: '1', username: 'an' });
  for (const text of [null, '', '{', 'null', '{}', '{"id":"1"}']) assert.equal(parseProfile(text), null);
});
