import test from 'node:test';
import assert from 'node:assert/strict';
import { comicPageProgress, DEFAULT_PREFS, lineHeight, readPrefs, resolveTheme } from '../src/services/readerPrefs.js';

test('reader settings fall back to defaults and keep voice settings', () => {
  assert.deepEqual(readPrefs(null), DEFAULT_PREFS);
  const prefs = readPrefs({ size: 99, spacing: 1.7, theme: 'neon', comic: 'page', rate: 1.25 });
  assert.deepEqual(prefs, { size: 21, spacing: 1.7, theme: 'light', comic: 'page', rate: 1.25 });
  // Cài đặt cũ chỉ có cỡ chữ và nền vẫn đọc được.
  assert.equal(readPrefs({ size: 26, theme: 'dark' }).spacing, 1.43);
});

test('line height follows font size and spacing', () => {
  assert.equal(lineHeight(21, 1.43), 30);
  assert.equal(lineHeight(21, 2), 42);
});

test('sepia stays sepia, system follows the phone', () => {
  assert.equal(resolveTheme('sepia', 'dark'), 'sepia');
  assert.equal(resolveTheme('system', 'dark'), 'dark');
  assert.equal(resolveTheme('system', null), 'light');
});

test('page mode reaches 100% only on the last page once it shows', () => {
  assert.equal(comicPageProgress(0, 4, false), 25);
  assert.equal(comicPageProgress(2, 4, false), 75);
  assert.equal(comicPageProgress(3, 4, false), 75);
  assert.equal(comicPageProgress(3, 4, true), 100);
  assert.equal(comicPageProgress(0, 0, false), 0);
});
