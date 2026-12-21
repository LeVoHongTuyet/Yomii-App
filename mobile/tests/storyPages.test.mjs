import assert from 'node:assert/strict';
import test from 'node:test';
import { mergeStoryPages } from '../src/services/storyPages.js';

test('repeated stories refresh data without adding duplicate rows or changing order', () => {
  const initial = [{ id: 3, viewCount: 5 }, { id: 1, viewCount: 2 }];
  const next = [{ id: 1, viewCount: 8 }, { id: 2, viewCount: 1 }];
  assert.deepEqual(mergeStoryPages(initial, next), [initial[0], next[0], next[1]]);
});
