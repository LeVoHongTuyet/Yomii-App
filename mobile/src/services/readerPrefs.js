// Cài đặt đọc dùng chung cho trình đọc truyện chữ, truyện tranh và màn Cài đặt.
export const FONT_SIZES = [17, 19, 21, 23, 26, 30];
export const SPACINGS = [[1.25, 'Hẹp'], [1.43, 'Vừa'], [1.7, 'Rộng'], [2, 'Rất rộng']];
export const THEMES = [['light', 'Kem'], ['sepia', 'Vàng giấy'], ['dark', 'Tối'], ['system', 'Theo máy']];
export const COMIC_MODES = [['scroll', 'Cuộn dọc'], ['page', 'Lật trang']];
export const DEFAULT_PREFS = { size: 21, spacing: 1.43, theme: 'light', comic: 'scroll' };

const allowed = {
  size: FONT_SIZES,
  spacing: SPACINGS.map(([value]) => value),
  theme: THEMES.map(([value]) => value),
  comic: COMIC_MODES.map(([value]) => value),
};

// Giữ các khóa khác (giọng đọc, tốc độ); giá trị lạ hoặc thiếu thì về mặc định.
export function readPrefs(stored) {
  const prefs = { ...(stored && typeof stored === 'object' ? stored : {}) };
  for (const [key, values] of Object.entries(allowed)) {
    if (!values.includes(prefs[key])) prefs[key] = DEFAULT_PREFS[key];
  }
  return prefs;
}

export function lineHeight(size, spacing) {
  return Math.round(size * spacing);
}

// 'system' theo chế độ sáng/tối của máy.
export function resolveTheme(theme, scheme) {
  return theme === 'system' ? (scheme === 'dark' ? 'dark' : 'light') : theme;
}

// Lật trang: tới trang cuối và ảnh trang cuối đã hiện thì xem như đọc hết chương.
export function comicPageProgress(index, total, lastLoaded) {
  if (total <= 0) return 0;
  if (index >= total - 1) return lastLoaded ? 100 : Math.floor(((total - 1) / total) * 100);
  return Math.floor(((index + 1) / total) * 100);
}
