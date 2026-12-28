const entities = { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", nbsp: ' ', hellip: '…',
  ldquo: '“', rdquo: '”', lsquo: '‘', rsquo: '’', mdash: '—', ndash: '–' };

function decode(match, name) {
  if (!name.startsWith('#')) return entities[name] ?? match;
  const code = name[1] === 'x' ? parseInt(name.slice(2), 16) : Number(name.slice(1));
  return code > 0 && code <= 0x10ffff ? String.fromCodePoint(code) : '';
}

// Both the UI and the synthesizer use UTF-16 offsets into the same cleaned text.
export function sentences(content) {
  const text = (content || '')
    .replace(/<!--[\s\S]*?-->|<(script|style)\b[^>]*>[\s\S]*?<\/\1>/gi, '')
    .replace(/<\/?(?:br|p|div|li|h[1-6]|blockquote)\b[^>]*>/gi, '\n')
    .replace(/<\/?[a-z][^>]*>/gi, '')
    .replace(/&(#[0-9]+|#x[\da-f]+|[a-z]+);/gi, decode);
  const rows = [];
  let start = 0;
  for (const line of text.split(/[\r\n]+/)) {
    let rest = line.trim().replace(/\s+/g, ' ');
    let paragraph = true;
    while (rest) {
      const end = /[.!?…]+[”’»"')\]]*(?=\s|$)/.exec(rest.slice(0, 201));
      let cut = end ? end.index + end[0].length : rest.length;
      if (cut > 200) {
        cut = rest.lastIndexOf(' ', 200);
        if (cut <= 0) cut = /[\uD800-\uDBFF]/.test(rest[199]) ? 199 : 200;
      }
      const part = rest.slice(0, cut);
      rows.push({ text: part, start, paragraph });
      start += part.length + 1;
      rest = rest.slice(cut).trimStart();
      paragraph = false;
    }
  }
  return rows;
}

export function locate(rows, position) {
  let low = 0, high = rows.length - 1;
  while (low < high) {
    const mid = Math.ceil((low + high) / 2);
    if (rows[mid].start <= position) low = mid;
    else high = mid - 1;
  }
  return low;
}

export function visibleOffset(y, height, viewport, scroll) {
  if (y >= scroll + 8 && y + height <= scroll + viewport - 12) return null;
  return Math.max(0, y - viewport * 0.24);
}

// Serialize native stops even when a new chapter mounts while the old one is closing.
let stopping = Promise.resolve();
export function createNarrator(speech, rows, initial, report) {
  let version = 0;
  let alarm;
  const total = rows.length ? rows.at(-1).start + rows.at(-1).text.length : 0;
  const index = Math.min(rows.length - 1, Math.max(0, initial.index || 0));
  const offset = Math.max(0, Math.min(initial.offset || 0, (rows[index]?.text.length || 1) - 1));
  let state = { index, offset, length: 0, playing: false, ended: !!initial.ended,
    voice: initial.voice, rate: initial.rate || 1, timer: null, total };

  function update(changes) {
    state = { ...state, ...changes };
    report(state);
  }
  function stop() {
    const token = ++version;
    stopping = stopping.catch(() => {}).then(() => speech.stop());
    return token;
  }
  function fail(token) {
    if (token !== version) return;
    ++version;
    clearTimeout(alarm);
    update({ playing: false, timer: null, error: 'Không thể phát giọng đọc. Hãy kiểm tra bộ đọc văn bản và giọng tiếng Việt trên máy.' });
  }
  function speak(token) {
    if (token !== version || !state.playing) return;
    const base = state.offset;
    const text = rows[state.index].text.slice(base);
    try {
      speech.speak(text, {
        language: state.voice?.language || 'vi-VN', voice: state.voice?.identifier, rate: state.rate,
        onBoundary: ({ charIndex, charLength }) => {
          if (token !== version || !Number.isInteger(charIndex) || charIndex < 0 || charIndex >= text.length) return;
          const length = charLength > 0 ? charLength : text.slice(charIndex).match(/^\S+/)?.[0].length || 0;
          update({ offset: base + charIndex, length: Math.min(length, text.length - charIndex) });
        },
        onDone: () => {
          if (token !== version) return;
          ++version;
          if (state.index + 1 === rows.length) {
            clearTimeout(alarm);
            // finished/stopAt: đọc hết chương thật sự (GM26 tự sang chương sau, trừ khi hẹn tắt ở cuối chương)
            update({ playing: false, ended: true, length: 0, timer: null, finished: true, stopAt: state.timer });
          } else {
            update({ index: state.index + 1, offset: 0, length: 0 });
            speak(version);
          }
        },
        onStopped: () => {
          if (token === version) {
            ++version;
            update({ playing: false });
          }
        },
        onError: () => fail(token),
      });
    } catch { fail(token); }
  }
  function move(index, offset, playing, changes = {}) {
    if (!rows[index]) return;
    const token = stop();
    update({ index, offset, playing, length: 0, ended: false, finished: false, error: null, ...changes });
    stopping.then(async () => {
      if (token !== version || !playing) return;
      await speech.prepare?.();
      // A pause or chapter change can occur while iOS activates its audio session.
      speak(token);
    }).catch(() => fail(token));
  }
  function pause() {
    if (!state.playing) return;
    const token = stop();
    stopping.catch(() => fail(token));
    update({ playing: false });
  }
  // until: giờ tắt (ms) khi giữ hẹn giờ từ chương trước sang (GM26)
  function timer(minutes, until) {
    clearTimeout(alarm);
    const end = minutes > 0 ? until || Date.now() + minutes * 60000 : null;
    update({ timer: minutes, until: end });
    if (end) alarm = setTimeout(() => {
      update({ timer: null, until: null });
      pause();
    }, Math.max(0, end - Date.now()));
  }
  return {
    current: () => state,
    pause, timer,
    toggle() {
      if (state.playing) pause();
      else if (state.ended) move(0, 0, true);
      else move(state.index, state.offset, true);
    },
    jump: (i, play = state.playing) => move(i, 0, play),
    seek(fraction) {
      if (!total) return;
      if (fraction >= 1) {
        pause();
        timer(null);
        update({ index: rows.length - 1, offset: 0, ended: true, length: 0 });
        return;
      }
      const pos = Math.floor(fraction * total);
      const i = locate(rows, pos);
      const str = rows[i].text;
      const at = str.lastIndexOf(' ', pos - rows[i].start) + 1;
      move(i, at, state.playing);
    },
    configure(changes) {
      if (state.playing) move(state.index, state.offset, true, changes);
      else update(changes);
    },
    close() {
      clearTimeout(alarm);
      pause();
      ++version;
      update({ timer: null });
    },
  };
}
