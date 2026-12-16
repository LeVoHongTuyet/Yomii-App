const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/story-search.js'), 'utf8');
function setup() {
    const elements = {};
    for (const id of ['storySearchForm', 'storyKeyword', 'clearStorySearch', 'storySearchResults', 'storySearchModals', 'storySearchStatus']) {
        elements[id] = { value: '', events: {}, children: [], action: 'http://localhost/yomiiapp/admin/stories',
            addEventListener(type, fn) { this.events[type] = fn; },
            setAttribute() {}, removeAttribute() {}, querySelectorAll() { return []; },
            replaceChildren(...nodes) { this.children = nodes; }, focus() {} };
    }
    const timers = new Map(); const calls = []; const urls = []; let nextId = 0;
    vm.runInNewContext(source, {
        document: { getElementById: id => elements[id], dispatchEvent() {} }, URL, AbortController,
        CustomEvent: class {}, bootstrap: { Modal: { getInstance() { return null; } } },
        history: { replaceState(a, b, url) { urls.push(url.toString()); } },
        DOMParser: class { parseFromString(html) { return { getElementById() { return { childNodes: [html] }; } }; } },
        setTimeout(fn) { timers.set(++nextId, fn); return nextId; }, clearTimeout(id) { timers.delete(id); },
        fetch(url, options) { return new Promise(resolve => calls.push({ url, options, resolve })); }
    });
    return { elements, calls, urls, flush() { const callbacks = [...timers.values()]; timers.clear(); callbacks.forEach(fn => fn()); } };
}
const settle = () => new Promise(resolve => setImmediate(resolve));
test('typing is debounced and stale responses cannot overwrite the latest result', async () => {
    const env = setup(); const input = env.elements.storyKeyword;
    input.value = 'a'; input.events.input({});
    input.value = 'ab'; input.events.input({});
    assert.equal(env.calls.length, 0);
    env.flush(); assert.equal(env.calls.length, 1);
    assert.equal(env.calls[0].url.searchParams.get('keyword'), 'ab');
    input.value = 'abc'; input.events.input({});
    assert.equal(env.calls[0].options.signal.aborted, true);
    env.flush();
    env.calls[1].resolve({ ok: true, text: async () => 'latest' }); await settle();
    env.calls[0].resolve({ ok: true, text: async () => 'stale' }); await settle();
    assert.equal(env.elements.storySearchResults.children[0], 'latest');
    assert.equal(env.elements.storySearchModals.children[0], 'latest');
    assert.match(env.urls[0], /keyword=abc/);
});
test('clearing restores all stories; errors keep existing results', async () => {
    const env = setup(); env.elements.storyKeyword.value = 'abc';
    env.elements.clearStorySearch.events.click({ preventDefault() {} }); env.flush();
    assert.equal(env.calls[0].url.searchParams.has('keyword'), false);
    env.calls[0].resolve({ ok: true, text: async () => 'all' }); await settle();
    env.elements.storyKeyword.value = 'xyz'; env.elements.storyKeyword.events.input({}); env.flush();
    env.calls[1].resolve({ ok: false }); await settle();
    assert.equal(env.elements.storySearchResults.children[0], 'all');
    assert.match(env.elements.storySearchStatus.textContent, /Không thể tìm kiếm/);
});

test('pagination keeps keyword and typing returns to the first page', () => {
    const env = setup(); env.elements.storyKeyword.value = 'mua';
    const link = { href: 'http://localhost/yomiiapp/admin/stories?keyword=mua&page=2', getAttribute() { return null; } };
    env.elements.storySearchResults.events.click({ target: { closest() { return link; } }, preventDefault() {} });
    env.flush();
    assert.equal(env.calls[0].url.searchParams.get('page'), '2');
    assert.equal(env.calls[0].url.searchParams.get('keyword'), 'mua');
    env.elements.storyKeyword.value = 'mua he'; env.elements.storyKeyword.events.input({}); env.flush();
    assert.equal(env.calls[1].url.searchParams.has('page'), false);
});
