// Đổi màu giao diện sáng sang chế độ tối mà không phải viết tay từng mã màu.
// - Nền/viền sáng (giấy kem, thẻ trắng, chip tím nhạt) -> nền tối, giữ chút sắc màu cũ.
// - Chữ/icon tối -> chữ sáng, giữ sắc màu (tím đậm -> tím sáng, đỏ -> hồng đỏ).
// - Màu nhấn đậm và header vốn đã tối thì giữ nguyên.

const cache = new Map();

function parse(color) {
  if (typeof color !== 'string') return null;
  const c = color.trim().toLowerCase();
  if (c === 'white') return [255, 255, 255, 1];
  if (c === 'black') return [0, 0, 0, 1];
  let m = c.match(/^#([0-9a-f]{3,8})$/);
  if (m) {
    let h = m[1];
    if (h.length === 3 || h.length === 4) h = [...h].map((x) => x + x).join('');
    if (h.length !== 6 && h.length !== 8) return null;
    const n = (i) => parseInt(h.slice(i, i + 2), 16);
    return [n(0), n(2), n(4), h.length === 8 ? n(6) / 255 : 1];
  }
  m = c.match(/^rgba?\(([^)]+)\)$/);
  if (m) {
    const p = m[1].split(',').map((x) => parseFloat(x));
    if (p.length < 3 || p.some(Number.isNaN)) return null;
    return [p[0], p[1], p[2], p[3] ?? 1];
  }
  return null;
}

function toHsl([r, g, b]) {
  r /= 255; g /= 255; b /= 255;
  const max = Math.max(r, g, b);
  const min = Math.min(r, g, b);
  const l = (max + min) / 2;
  if (max === min) return [0, 0, l];
  const d = max - min;
  const s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
  const h = max === r ? (g - b) / d + (g < b ? 6 : 0) : max === g ? (b - r) / d + 2 : (r - g) / d + 4;
  return [h * 60, s, l];
}

function fromHsl(h, s, l) {
  const k = (n) => (n + h / 30) % 12;
  const a = s * Math.min(l, 1 - l);
  const f = (n) => Math.round(255 * (l - a * Math.max(-1, Math.min(k(n) - 3, 9 - k(n), 1))));
  return [f(0), f(8), f(4)];
}

const hex = (n) => n.toString(16).padStart(2, '0');

function format([r, g, b], alpha) {
  if (alpha < 1) return `rgba(${r},${g},${b},${+alpha.toFixed(3)})`;
  return `#${hex(r)}${hex(g)}${hex(b)}`;
}

// kind: 'bg' cho nền, viền, bóng; 'fg' cho chữ, icon; 'grad' cho màu gradient (chỉ làm tối màu sáng)
export function darkColor(color, kind = 'bg') {
  const key = kind + color;
  if (cache.has(key)) return cache.get(key);
  const rgba = parse(color);
  let out = color;
  if (rgba && !(rgba[3] === 0)) {
    const [h, s, l] = toHsl(rgba);
    const alpha = rgba[3];
    if ((kind === 'bg' || kind === 'grad') && l > 0.6) {
      // Trắng nhất -> tối nhất. Giữ ít độ bão hòa để nền kem/tím vẫn có sắc
      const nl = 0.075 + (1 - l) * 0.42;
      out = format(fromHsl(h, Math.min(s, 1) * 0.35, nl), alpha);
    } else if (kind === 'bg' && alpha < 1 && l < 0.3) {
      // Lớp phủ đen mờ (viền, bóng, ô chọn) -> lớp phủ trắng mờ
      out = format([255, 255, 255], Math.min(alpha * 1.1, 1));
    } else if (kind === 'fg' && l < 0.55) {
      const nl = Math.min(0.93, 0.96 - l * 0.45);
      out = format(fromHsl(h, Math.min(s, 0.85), nl), alpha);
    }
  }
  cache.set(key, out);
  return out;
}

const FG = new Set(['color', 'tintColor', 'textDecorationColor', 'placeholderTextColor']);
const BG = new Set([
  'backgroundColor', 'borderColor', 'borderTopColor', 'borderBottomColor', 'borderLeftColor',
  'borderRightColor', 'borderStartColor', 'borderEndColor', 'shadowColor', 'overlayColor',
]);

function themeValue(value, kind) {
  if (typeof value === 'string') return darkColor(value, kind);
  return value;
}

// Đổi màu cho một style (object, mảng style hoặc kết quả StyleSheet.create)
export function themeStyle(style) {
  if (!style || typeof style !== 'object') return style;
  if (Array.isArray(style)) return style.map(themeStyle);
  const out = {};
  for (const [k, v] of Object.entries(style)) {
    if (FG.has(k)) out[k] = themeValue(v, 'fg');
    else if (BG.has(k)) out[k] = themeValue(v, 'bg');
    else if (k === 'boxShadow' && typeof v === 'string') out[k] = v.replace(/rgba\([^)]+\)/g, 'rgba(0,0,0,0.45)');
    else out[k] = v;
  }
  return out;
}

const sheetCache = new WeakMap();

export function themeStyles(styles) {
  if (sheetCache.has(styles)) return sheetCache.get(styles);
  const out = {};
  for (const [name, style] of Object.entries(styles)) out[name] = themeStyle(style);
  sheetCache.set(styles, out);
  return out;
}
