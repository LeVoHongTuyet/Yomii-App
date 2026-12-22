import test from 'node:test';
import assert from 'node:assert/strict';
import { browseRoute, sectionTitle } from '../src/services/browse.js';

test('each "see all" section opens its own page with the story type kept', () => {
  assert.deepEqual(browseRoute('updates', 'COMIC'),
    { pathname: '/browse/[section]', params: { section: 'updates', type: 'COMIC' } });
  assert.equal(sectionTitle('picks'), 'Có thể bạn sẽ thích');
});

test('unknown sections fall back to the popular list', () => {
  assert.equal(browseRoute('lạ').params.section, 'popular');
  assert.equal(sectionTitle(undefined), 'Thịnh hành');
});
