import test from 'node:test';
import assert from 'node:assert/strict';
import { sentences, createNarrator, visibleOffset } from '../src/services/narration.js';

const tick = () => new Promise(resolve => setImmediate(resolve));

test('wait for audio activation, cancel pending playback on pause, reactivate on resume', async () => {
  const calls = [];
  let activate;
  const player = createNarrator({
    stop: async () => {},
    prepare: () => new Promise(resolve => { activate = resolve; }),
    speak: text => calls.push(text),
  }, rows, {}, () => {});
  player.toggle();
  await tick();
  assert.deepEqual(calls, []);
  player.pause();
  activate();
  await tick();
  assert.deepEqual(calls, []);
  player.toggle();
  await tick();
  activate();
  await tick();
  assert.deepEqual(calls, [rows[0].text]);
});
const rows = sentences('Sân ga cũ. Cơn mưa rơi! Về thôi?');
function setup(initial = {}, input = rows) {
  const calls = [];
  const driver = {
    stop: async () => {},
    speak: (text, options) => calls.push({ text, ...options }),
  };
  return { calls, player: createNarrator(driver, input, initial, () => {}) };
}

test('HTML, Vietnamese punctuation, line breaks and long chapters', () => {
  const text = '<p>Hạ &amp; An.</p><script>hidden</script>“Lá thư!”<br>Đúng rồi…';
  assert.deepEqual(sentences(text).map(r => r.text), ['Hạ & An.', '“Lá thư!”', 'Đúng rồi…']);
  const long = 'Mùa thu và những chiếc lá '.repeat(2500).trim();
  const parts = sentences(long);
  assert.ok(parts.every(r => r.text.length <= 200));
  assert.equal(parts.map(r => r.text).join(' '), long);
  assert.equal(sentences('😀'.repeat(300)).map(r => r.text).join(''), '😀'.repeat(300));
  assert.deepEqual(sentences(''), []);
});

test('boundary, stop, resume, speed and stale callbacks', async () => {
  const { player, calls } = setup();
  player.toggle(); await tick();
  calls[0].onBoundary({ charIndex: 4, charLength: 2 });
  assert.equal(player.current().length, 2);
  player.pause(); calls[0].onDone();
  player.toggle(); await tick();
  assert.equal(calls[1].text, 'ga cũ.');
  calls[1].onBoundary({ charIndex: 3 });
  player.configure({ rate: 1.5, voice: { identifier: 'vi', language: 'vi-VN' } });
  await tick();
  assert.equal(calls[2].text, 'cũ.');
  assert.equal(calls[2].rate, 1.5);
  assert.equal(calls[2].voice, 'vi');
  calls[1].onStopped();
  assert.equal(player.current().playing, true);
  player.close();
  calls[2].onDone();
  assert.equal(calls.length, 3);
});

test('rapid play/pause, sequential fallback without boundaries, chapter end', async () => {
  const { player, calls } = setup();
  player.toggle(); player.toggle(); player.toggle(); await tick();
  assert.equal(calls.length, 1);
  player.timer(-1);
  for (let i = 0; i < rows.length; i++) {
    assert.equal(calls[i].text, rows[i].text);
    calls[i].onDone();
    calls[i].onDone();
  }
  assert.equal(player.current().ended, true);
  assert.equal(player.current().playing, false);
  assert.equal(player.current().timer, null);
});

test('restore is silent, seek and change sentence', async () => {
  const { player, calls } = setup({ index: 1, offset: 4 });
  await tick();
  assert.equal(calls.length, 0);
  player.toggle(); await tick();
  assert.equal(calls[0].text, 'mưa rơi!');
  player.jump(2); await tick();
  assert.equal(calls[1].text, 'Về thôi?');
  player.seek(0); await tick();
  assert.equal(calls[2].text, 'Sân ga cũ.');
  player.seek(1);
  assert.equal(player.current().playing, false);
});

test('sleep timer pauses at last boundary', async t => {
  t.mock.timers.enable({ apis: ['setTimeout'] });
  const { player, calls } = setup();
  player.toggle(); await tick();
  calls[0].onBoundary({ charIndex: 4 });
  player.timer(5);
  t.mock.timers.tick(300000);
  assert.equal(player.current().playing, false);
  assert.equal(player.current().offset, 4);
});

test('scroll only if outside viewport', () => {
  assert.equal(visibleOffset(120, 42, 300, 100), null);
  assert.equal(visibleOffset(395, 42, 300, 100), 323);
  assert.equal(visibleOffset(20, 60, 300, 100), 0);
});
