// Chế độ tối (F10): đổi màu thiết kế cho nền sáng sang màu tương ứng trên nền tối.
// Giữ sắc độ, đảo độ sáng: nền kem/trắng thành nền gần đen, chữ đen thành chữ gần trắng,
// màu nhấn (tím, đỏ, xanh) sáng lên một chút để đọc rõ trên nền tối.
export const THEME_CHOICES = [
  ['system', 'Theo máy'],
  ['light', 'Sáng'],
  ['dark', 'Tối'],
];

export function themeLabel(choice) {
  return (THEME_CHOICES.find(([value]) => value === choice) ?? THEME_CHOICES[0])[1];
}

export function normalizeChoice(value) {
  return THEME_CHOICES.some(([choice]) => choice === value) ? value : 'system';
}

export function isDarkChoice(choice, systemScheme) {
  const value = normalizeChoice(choice);
  return value === 'dark' || (value === 'system' && systemScheme === 'dark');
}

function parse(hex) {
  let body = hex.slice(1);
  if (body.length === 3 || body.length === 4) body = [...body].map((ch) => ch + ch).join('');
  if (!/^[0-9a-f]{6}([0-9a-f]{2})?$/i.test(body)) return null;
  const n = (i) => parseInt(body.slice(i, i + 2), 16) / 255;
  return { r: n(0), g: n(2), b: n(4), alpha: body.length === 8 ? body.slice(6) : '' };
}

function toHsl({ r, g, b }) {
  const max = Math.max(r, g, b);
  const min = Math.min(r, g, b);
  const l = (max + min) / 2;
  if (max === min) return { h: 0, s: 0, l };
  const d = max - min;
  const s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
  const h = max === r ? (g - b) / d + (g < b ? 6 : 0) : max === g ? (b - r) / d + 2 : (r - g) / d + 4;
  return { h: h / 6, s, l };
}

function fromHsl({ h, s, l }) {
  if (s === 0) return { r: l, g: l, b: l };
  const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
  const p = 2 * l - q;
  const channel = (t) => {
    const x = t < 0 ? t + 1 : t > 1 ? t - 1 : t;
    if (x < 1 / 6) return p + (q - p) * 6 * x;
    if (x < 1 / 2) return q;
    if (x < 2 / 3) return p + (q - p) * (2 / 3 - x) * 6;
    return p;
  };
  return { r: channel(h + 1 / 3), g: channel(h), b: channel(h - 1 / 3) };
}

const byte = (v) => Math.round(Math.min(1, Math.max(0, v)) * 255).toString(16).padStart(2, '0');

// Màu không phải mã hex (tên màu, rgba, transparent) giữ nguyên.
export function darkColor(color) {
  if (typeof color !== 'string' || color[0] !== '#') return color;
  const rgb = parse(color);
  if (!rgb) return color;
  const hsl = toHsl(rgb);
  // Trắng → #121212, đen → #f0f0f0; màu nhấn độ sáng ~0.4 → ~0.6
  const l = 0.07 + 0.87 * (1 - hsl.l);
  // Nền rất nhạt đổi thành nền tối thì bớt rực để đỡ chói
  const s = hsl.l > 0.85 ? Math.min(hsl.s, 0.35) : hsl.s;
  const out = fromHsl({ h: hsl.h, s, l });
  return '#' + byte(out.r) + byte(out.g) + byte(out.b) + rgb.alpha;
}

// Màu Tailwind dùng trong các className của app (màu thiết kế cho nền sáng)
export const TAILWIND_COLORS = {
  white: '#ffffff',
  black: '#000000',
  'gray-50': '#f9fafb',
  'gray-100': '#f3f4f6',
  'gray-200': '#e5e7eb',
  'gray-500': '#6b7280',
  'gray-700': '#374151',
  'gray-900': '#111827',
  'neutral-400': '#a3a3a3',
  'red-50': '#fef2f2',
  'red-700': '#b91c1c',
  'green-50': '#f0fdf4',
  'green-700': '#15803d',
  'violet-100': '#ede9fe',
  'violet-400': '#a78bfa',
};
const COLOR_PROPS = { bg: 'backgroundColor', text: 'color', border: 'borderColor' };

// Ở chế độ tối: tách lớp màu (bg-/text-/border-) ra thành style đã đổi màu, các lớp khác giữ nguyên.
// Màu thương hiệu (primary) và chữ trắng không đổi. Nền khi bấm (active:bg-…) màu sáng thì bỏ.
export function splitColorClasses(classes, toColor) {
  const keep = [];
  const style = {};
  for (const name of String(classes ?? '').split(/\s+/).filter(Boolean)) {
    if (/^active:bg-/.test(name) && TAILWIND_COLORS[name.slice(10)]) continue;
    const match = /^(bg|text|border)-(.+)$/.exec(name);
    const hex = match && TAILWIND_COLORS[match[2]];
    if (hex && !(match[2] === 'white' && match[1] === 'text')) style[COLOR_PROPS[match[1]]] = toColor(hex);
    else keep.push(name);
  }
  return { className: keep.join(' '), style };
}
