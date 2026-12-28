// Hàm thuần cho trang Khám phá, tách riêng để test được.

// Bỏ dấu và chữ hoa từng ký tự, giữ nguyên vị trí để tô đúng đoạn trong tên gốc
function fold(char) {
  if (char === 'đ' || char === 'Đ') return 'd';
  return char.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
}

// Chia tên truyện thành các đoạn, đoạn khớp từ khóa (không phân biệt dấu, hoa thường) có match = true
export function highlightParts(title = '', keyword = '') {
  const word = [...keyword.trim()].map(fold).join('');
  if (!word) return [{ text: title, match: false }];
  const chars = [...title];
  const folded = chars.map(fold);
  const parts = [];
  let plain = '';
  for (let i = 0; i < chars.length;) {
    if (folded.slice(i, i + word.length).join('') === word) {
      if (plain) parts.push({ text: plain, match: false });
      plain = '';
      parts.push({ text: chars.slice(i, i + word.length).join(''), match: true });
      i += word.length;
    } else {
      plain += chars[i];
      i += 1;
    }
  }
  if (plain) parts.push({ text: plain, match: false });
  return parts;
}

// Màu ô thể loại kiểu bento: [nền, chữ, biểu tượng mờ]
export const bentoColors = [
  ['#ff8fb1', '#5e0f2c', '#ffc2d5'],
  ['#8fd3b6', '#0b4a33', '#c5ecdb'],
  ['#ffc56b', '#5c3600', '#ffe2b0'],
  ['#9fc2ff', '#0f3570', '#d0e1ff'],
  ['#b996ff', '#33106e', '#dccbff'],
];

// Lưới bento: ô to 2x2, ba ô nhỏ, một ô ngang 2 cột, rồi ô "+N nữa" nếu còn thể loại.
// Thể loại nhiều truyện được đặt vào ô to trước.
export function bentoLayout(categories = []) {
  const sorted = [...categories].sort((a, b) => (b.storyCount ?? 0) - (a.storyCount ?? 0));
  const shown = sorted.slice(0, 5);
  const sizes = ['big', 'small', 'small', 'small', 'wide'];
  return {
    tiles: shown.map((category, index) => ({ category, size: sizes[index], color: bentoColors[index % bentoColors.length] })),
    more: Math.max(0, sorted.length - shown.length),
  };
}

// Từ khóa tìm gần đây: mới nhất lên đầu, không trùng (không phân biệt hoa thường), tối đa 6
export function rememberSearch(list = [], keyword = '') {
  const word = keyword.trim();
  if (word.length < 2) return list;
  return [word, ...list.filter((item) => item.toLowerCase() !== word.toLowerCase())].slice(0, 6);
}

export function compactNumber(n = 0) {
  if (n >= 1000000) return `${(n / 1000000).toFixed(1).replace(/\.0$/, '').replace('.', ',')}tr`;
  if (n >= 1000) return `${(n / 1000).toFixed(1).replace(/\.0$/, '').replace('.', ',')}k`;
  return String(n);
}
