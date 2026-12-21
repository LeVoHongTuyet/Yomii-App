import assert from 'node:assert/strict';
import test from 'node:test';
import { mergeReadingHistory, sameHistory } from '../src/services/librarySync.js';

test('unchanged history is recognised after a sync, any real change is not', () => {
  const rows = [{ storyId: 2, id: 21, number: 1, type: 'NOVEL', percent: 40, readAt: 200 },
    { storyId: 1, id: 11, number: 3, type: 'COMIC', percent: 100, readAt: 100 }];
  assert.ok(sameHistory(rows, mergeReadingHistory(rows, rows.map(row => ({ ...row })))));
  assert.ok(sameHistory([], []));
  assert.ok(!sameHistory(rows, rows.slice(1)));
  assert.ok(!sameHistory(rows, [...rows].reverse()));
  assert.ok(!sameHistory(rows, [{ ...rows[0], percent: 50 }, rows[1]]));
});
