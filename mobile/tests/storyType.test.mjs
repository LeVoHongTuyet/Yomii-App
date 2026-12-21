import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import test from 'node:test';
import { storyTypeName } from '../src/services/storyType.js';

test('mỗi loại truyện có một tên', () => {
  assert.equal(storyTypeName('COMIC'), 'Truyện tranh');
  assert.equal(storyTypeName('NOVEL'), 'Truyện chữ');
});

test('các màn hình không tự ghi tên loại truyện', () => {
  const src = new URL('../src/', import.meta.url);
  const files = readdirSync(src, { recursive: true })
    .map((file) => file.replaceAll('\\', '/'))
    .filter((file) => /\.jsx?$/.test(file) && file !== 'services/storyType.js');
  assert.ok(files.length > 10);
  for (const file of files) {
    assert.doesNotMatch(readFileSync(new URL(file, src), 'utf8'), /['"](Tiểu thuyết|Truyện chữ|Truyện tranh)['"]/, file);
  }
});
