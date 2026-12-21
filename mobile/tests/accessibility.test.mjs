import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import test from 'node:test';

const src = new URL('../src/', import.meta.url);

// Lấy trọn thẻ mở, bỏ qua dấu > nằm trong { }
function openingTags(code, name) {
  return [...code.matchAll(new RegExp(`<${name}\\b`, 'g'))].map(({ index }) => {
    let depth = 0;
    let end = index;
    for (; end < code.length; end += 1) {
      if (code[end] === '{') depth += 1;
      if (code[end] === '}') depth -= 1;
      if (code[end] === '>' && depth === 0) break;
    }
    return { tag: code.slice(index, end + 1), line: code.slice(0, index).split('\n').length };
  });
}

// Câu trong truyện chữ bấm được để nghe từ câu đó, nhưng vẫn phải được đọc như chữ thường
const sentence = (tag) => tag.includes('onPress={tap ?');

test('mọi chỗ bấm được đều báo vai trò cho trình đọc màn hình', () => {
  const missing = [];
  let count = 0;
  for (const file of readdirSync(src, { recursive: true }).filter((name) => name.endsWith('.jsx'))) {
    const code = readFileSync(new URL(file.replaceAll('\\', '/'), src), 'utf8');
    const tags = [...openingTags(code, 'Pressable'), ...openingTags(code, 'Text').filter(({ tag }) => /\bonPress=/.test(tag))];
    count += tags.length;
    for (const { tag, line } of tags) if (!tag.includes('accessibilityRole=') && !sentence(tag)) missing.push(`${file}:${line}`);
  }
  assert.ok(count > 50);
  assert.deepEqual(missing, []);
});
