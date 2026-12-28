import assert from 'node:assert/strict';
import test from 'node:test';
import { avatarTone, commentTime, initials, mergeComments, patchComment } from '../src/services/comments.js';

test('ngày giờ bình luận giữ đúng giờ server, không lệch theo múi giờ máy', () => {
  assert.equal(commentTime('2026-12-27T20:41:05.123'), '27/12/2026 20:41');
  assert.equal(commentTime('2026-01-03T07:05:00'), '03/01/2026 07:05');
  assert.equal(commentTime(null), '');
});

test('chữ cái đầu lấy từ họ tên, không có thì lấy tên đăng nhập', () => {
  assert.equal(initials({ displayName: 'Lê Mèo', username: 'lemeo09' }), 'LM');
  assert.equal(initials({ displayName: 'Nguyễn Văn An', username: 'an' }), 'VA');
  assert.equal(initials({ displayName: null, username: 'minhanh' }), 'M');
});

test('cùng một người luôn cùng màu ảnh đại diện', () => {
  assert.deepEqual(avatarTone('lemeo09'), avatarTone('lemeo09'));
  assert.ok(avatarTone('').bg);
});

test('gộp trang bình luận bỏ phần trùng và sửa đúng bình luận', () => {
  const list = mergeComments([{ id: 1 }, { id: 2 }], [{ id: 2 }, { id: 3 }]);
  assert.deepEqual(list.map((c) => c.id), [1, 2, 3]);
  const liked = patchComment(list, 2, (c) => ({ liked: true, likeCount: (c.likeCount ?? 0) + 1 }));
  assert.deepEqual(liked[1], { id: 2, liked: true, likeCount: 1 });
  assert.equal(liked[0], list[0]);
});
