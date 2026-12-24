import assert from 'node:assert/strict';
import test from 'node:test';
import { badgeText, rankValue, ratingText, reasonsFor, starIcons } from '../src/services/community.js';

test('sao hiện theo điểm trung bình, có nửa sao', () => {
  assert.deepEqual(starIcons(4.1), ['star', 'star', 'star', 'star', 'star-outline']);
  assert.deepEqual(starIcons(4.3), ['star', 'star', 'star', 'star', 'star-half']);
  assert.deepEqual(starIcons(3.5), ['star', 'star', 'star', 'star-half', 'star-outline']);
  assert.deepEqual(starIcons(0), Array(5).fill('star-outline'));
  assert.deepEqual(starIcons(9), Array(5).fill('star'));
});

test('dòng đánh giá', () => {
  assert.equal(ratingText({ average: 0, count: 0 }), 'Chưa có đánh giá');
  assert.equal(ratingText(null), 'Chưa có đánh giá');
  assert.equal(ratingText({ average: 4.25, count: 12 }), '4,3 · 12 lượt đánh giá');
});

test('lý do báo cáo khác nhau cho truyện và bình luận', () => {
  assert.ok(reasonsFor('COMMENT').some(r => r.key === 'SPOILER'));
  assert.ok(!reasonsFor('COMMENT').some(r => r.key === 'COPYRIGHT'));
  assert.ok(reasonsFor('STORY').some(r => r.key === 'COPYRIGHT'));
  assert.equal(reasonsFor('STORY').at(-1).key, 'OTHER');
});

test('giá trị trên bảng xếp hạng', () => {
  assert.equal(rankValue('views', { value: 1530, count: 1530 }), '1.5K lượt xem');
  assert.equal(rankValue('favorites', { value: 12, count: 12 }), '12 lượt thích');
  assert.equal(rankValue('rating', { value: 4.5, count: 8 }), '4,5★ · 8 lượt');
});

test('số trên chấm đỏ', () => {
  assert.equal(badgeText(0), '');
  assert.equal(badgeText(7), '7');
  assert.equal(badgeText(120), '99+');
});
