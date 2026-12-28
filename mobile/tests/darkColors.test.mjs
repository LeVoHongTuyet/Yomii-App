import assert from 'node:assert/strict';
import test from 'node:test';

import { darkColor, themeStyle } from '../src/services/darkColors.js';

const light = (c) => {
  const h = c.replace('#', '');
  const [r, g, b] = [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16) / 255);
  return (Math.max(r, g, b) + Math.min(r, g, b)) / 2;
};

test('nền sáng thành nền tối', () => {
  for (const c of ['#fff', '#fffcf8', '#efe2ff', '#f6f7fb']) assert.ok(light(darkColor(c, 'bg')) < 0.2, c);
});

test('chữ tối thành chữ sáng, chữ trắng giữ nguyên', () => {
  for (const c of ['#18131b', '#241630', '#7014b0']) assert.ok(light(darkColor(c, 'fg')) > 0.7, c);
  assert.equal(darkColor('#fff', 'fg'), '#fff');
});

test('màu nhấn đậm và header tối giữ nguyên làm nền', () => {
  assert.equal(darkColor('#7c16e0', 'bg'), '#7c16e0');
  assert.equal(darkColor('#31043f', 'bg'), '#31043f');
});

test('giữ độ trong suốt và bỏ qua giá trị lạ', () => {
  assert.match(darkColor('rgba(255,255,255,0.96)', 'bg'), /^rgba\(.+,0\.96\)$/);
  assert.equal(darkColor('transparent', 'bg'), 'transparent');
  assert.equal(darkColor(undefined, 'bg'), undefined);
});

test('themeStyle đổi đúng thuộc tính màu', () => {
  const out = themeStyle({ backgroundColor: '#fff', color: '#18131b', width: 10 });
  assert.equal(out.width, 10);
  assert.ok(light(out.backgroundColor) < 0.2);
  assert.ok(light(out.color) > 0.7);
});
