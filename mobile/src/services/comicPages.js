const fallbackRatio = 2 / 3;

function ratioOf({ width, height }) {
  return Number.isFinite(width) && width > 0 && Number.isFinite(height) && height > 0 ? width / height : null;
}

export async function prepareComicPages(pages, getSize, timeoutMs = 7000) {
  const ratios = pages.map(ratioOf);
  const unknown = pages.flatMap((page, index) => !ratios[index] && page.imageUrl ? [index] : []);
  if (unknown.length) {
    let cursor = 0;
    let active = true;
    let timer;
    const timeout = new Promise(resolve => { timer = setTimeout(resolve, timeoutMs); });
    const workers = Array.from({ length: Math.min(4, unknown.length) }, async () => {
      while (active && cursor < unknown.length) {
        const index = unknown[cursor++];
        try {
          const dimensions = await getSize(pages[index].imageUrl);
          if (active) ratios[index] = ratioOf(dimensions);
        } catch {
          // Opaque or broken URLs keep a fixed placeholder instead of changing afterward.
        }
      }
    });
    await Promise.race([Promise.all(workers), timeout]);
    active = false;
    clearTimeout(timer);
  }
  return pages.map((page, index) => ({ ...page, ratio: ratios[index] ?? fallbackRatio }));
}

export function comicLayout(pages, width) {
  let offset = 0;
  const rows = pages.map(({ ratio }, index) => {
    const length = Math.max(1, Math.round(width / ratio));
    const row = { index, offset, length };
    offset += length;
    return row;
  });
  return { rows, total: offset };
}

export function comicProgress(offset, viewport, layout, loaded) {
  if (viewport <= 0 || !layout.rows.length) return 0;
  const { rows, total } = layout;
  const distance = total - viewport;
  const allReady = loaded.size === rows.length;
  if (distance <= 0) return allReady ? 100 : 0;
  if (offset >= distance - 1 && allReady) return 100;
  const edge = Math.min(total, offset + viewport);
  const visible = rows.findIndex(row => row.offset + row.length >= edge);
  if (!loaded.has(visible)) return 0;
  return Math.min(99, Math.floor(Math.max(0, offset) / distance * 100));
}
