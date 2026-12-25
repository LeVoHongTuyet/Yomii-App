import assert from 'node:assert/strict';
import test from 'node:test';
import { activeFilterCount, exploreQuery, toggleCategory } from '../src/services/exploreFilters.js';

test('chọn và bỏ chọn nhiều thể loại', () => {
  assert.deepEqual(toggleCategory([], 3), [3]);
  assert.deepEqual(toggleCategory([3, 5], 3), [5]);
  assert.deepEqual(toggleCategory([5], 2), [5, 2]);
});

test('đổi bộ lọc thành tham số gửi server', () => {
  assert.deepEqual(exploreQuery({ keyword: 'rồng', categories: [5, 2], status: 'Hoàn thành', length: 2, sort: 'rating' }), {
    keyword: 'rồng', categories: '2,5', status: 'Hoàn thành', minChapters: 20, maxChapters: 100, sort: 'rating',
  });
  assert.deepEqual(exploreQuery({ typeFilter: { type: 'NOVEL' } }), {
    keyword: '', type: 'NOVEL', categories: '', status: '', minChapters: '', maxChapters: '', sort: 'new',
  });
  assert.equal(exploreQuery({ length: 1 }).maxChapters, 19);
  assert.equal(exploreQuery({ length: 3 }).minChapters, 101);
});

test('đếm bộ lọc đang bật', () => {
  assert.equal(activeFilterCount({}), 0);
  assert.equal(activeFilterCount({ categories: [1, 2], status: 'Hoàn thành', length: 1 }), 4);
});
