import assert from 'node:assert/strict';
import test from 'node:test';
import { bentoLayout, compactNumber, highlightParts, rememberSearch } from '../src/services/explore.js';

test('tô chữ khớp từ khóa không phân biệt dấu và chữ hoa', () => {
  assert.deepEqual(highlightParts('Chú Mèo đi lạc', 'meo'), [
    { text: 'Chú ', match: false }, { text: 'Mèo', match: true }, { text: ' đi lạc', match: false },
  ]);
  assert.deepEqual(highlightParts('Đi rồi lại đi', 'di').filter((p) => p.match).map((p) => p.text), ['Đi', 'đi']);
  assert.deepEqual(highlightParts('Bà ơi', ''), [{ text: 'Bà ơi', match: false }]);
});

test('lưới thể loại đặt thể loại nhiều truyện vào ô to và đếm phần còn lại', () => {
  const categories = Array.from({ length: 8 }, (_, i) => ({ id: i, storyCount: i }));
  const { tiles, more } = bentoLayout(categories);
  assert.deepEqual(tiles.map((t) => t.category.id), [7, 6, 5, 4, 3]);
  assert.deepEqual(tiles.map((t) => t.size), ['big', 'small', 'small', 'small', 'wide']);
  assert.equal(more, 3);
  assert.deepEqual(bentoLayout([{ id: 1 }]).tiles.length, 1);
});

test('từ khóa gần đây không trùng, mới nhất trước, tối đa 6', () => {
  let list = [];
  for (const word of ['mèo', 'bà', 'Mèo ', 'a', 'cây', 'gió', 'mưa', 'nắng', 'trăng']) list = rememberSearch(list, word);
  assert.deepEqual(list, ['trăng', 'nắng', 'mưa', 'gió', 'cây', 'Mèo']);
});

test('số lượt xem gọn', () => {
  assert.equal(compactNumber(530), '530');
  assert.equal(compactNumber(1200), '1,2k');
  assert.equal(compactNumber(2000), '2k');
});
