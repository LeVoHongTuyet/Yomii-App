import test from 'node:test';
import assert from 'node:assert/strict';
import { darkColor, isDarkChoice, normalizeChoice, splitColorClasses, themeLabel } from '../src/services/palette.js';

const lightness = (hex) => {
  const [r, g, b] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255);
  return (Math.max(r, g, b) + Math.min(r, g, b)) / 2;
};

test('theme choice follows the phone only when "Theo máy" is picked', () => {
  assert.equal(isDarkChoice('system', 'dark'), true);
  assert.equal(isDarkChoice('system', 'light'), false);
  assert.equal(isDarkChoice('light', 'dark'), false);
  assert.equal(isDarkChoice('dark', 'light'), true);
  assert.equal(normalizeChoice('weird'), 'system');
  assert.equal(themeLabel('dark'), 'Tối');
});

test('dark colors flip light backgrounds to dark and dark text to light', () => {
  assert.ok(lightness(darkColor('#ffffff')) < 0.15);
  assert.ok(lightness(darkColor('#f6f7fb')) < 0.2);
  assert.ok(lightness(darkColor('#18131b')) > 0.8);
  // giữ độ trong suốt
  assert.match(darkColor('#ffffffaa'), /aa$/i);
});

test('tailwind color classes become dark styles, brand and layout classes stay', () => {
  const { className, style } = splitColorClasses('rounded-xl border border-gray-200 bg-white text-gray-900 bg-primary', darkColor);
  assert.equal(className, 'rounded-xl border bg-primary');
  assert.ok(lightness(style.backgroundColor) < 0.15);
  assert.ok(lightness(style.color) > 0.8);
  assert.equal(splitColorClasses('text-sm text-white active:bg-gray-50', darkColor).className, 'text-sm text-white');
});
