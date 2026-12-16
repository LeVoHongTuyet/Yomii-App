const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/pages.js'), 'utf8');

// DOM nhỏ để kiểm tra thứ tự FileList mà không cần tải thư viện bên ngoài
class Element {
    constructor(tag = 'div') {
        this.tag = tag;
        this.children = [];
        this.events = {};
        this.dataset = {};
        this.value = '';
        this.disabled = false;
        this.hidden = false;
        this.style = {};
    }
    append(...children) { this.children.push(...children); }
    replaceChildren(...children) { this.children = children; this.value = ''; }
    addEventListener(event, handler) { this.events[event] = handler; }
    dispatch(event, detail = {}) { this.events[event]?.(detail); }
    setAttribute(name, value) { this[name] = value; }
    cloneNode() { const copy = new Element(this.tag); Object.assign(copy, this); copy.dataset = { ...this.dataset }; return copy; }
    get options() { return this.children; }
}
function setup(initialStory = '', initialChapter = '') {
    const ids = {};
    for (const id of ['uploadStoryId', 'uploadChapterId', 'chapterChoiceHelp', 'uploadChapterOptions',
            'createPagesForm', 'pageFiles', 'pageFilesPreview', 'pageFilesCount', 'pageFilesSummary', 'pageFilesError',
            'uploadPagesButton', 'sortPageFiles']) ids[id] = new Element();
    const chapter = (id, storyId) => {
        const option = new Element('option');
        option.value = id;
        option.dataset.storyId = storyId;
        return option;
    };
    const options = [chapter('11', '1'), chapter('12', '1'), chapter('21', '2')];
    ids.uploadChapterOptions.content = { querySelectorAll: () => options };
    ids.uploadStoryId.value = initialStory;
    ids.uploadChapterId.dataset.selectedChapter = initialChapter;
    const revoked = [];
    class Transfer {
        constructor() { this.files = []; this.items = { add: file => this.files.push(file) }; }
    }
    const window = new Element();
    vm.runInNewContext(source, {
        document: { getElementById: id => ids[id], createElement: tag => new Element(tag) },
        window, DataTransfer: Transfer,
        URL: { createObjectURL: file => 'blob:' + file.name, revokeObjectURL: url => revoked.push(url) }
    });
    return {
        ids, revoked, window,
        select(files) { ids.pageFiles.files = files; ids.pageFiles.dispatch('change'); },
        names() { return Array.from(ids.pageFiles.files, file => file.name); },
        click(row, control) { ids.pageFilesPreview.children[row].children[2].children[control].dispatch('click'); }
    };
}
const file = (name, size = 100, type = 'image/png') => ({ name, size, type });

test('sorts new files naturally and creates a preview for each file', () => {
    const ui = setup();
    ui.select([file('10.png'), file('2.png'), file('1.png')]);
    assert.deepEqual(ui.names(), ['1.png', '2.png', '10.png']);
    assert.equal(ui.ids.pageFilesPreview.children.length, 3);
    assert.equal(ui.ids.uploadPagesButton.textContent, 'Tải lên 3 ảnh');
    assert.equal(ui.ids.pageFilesPreview.children[0].children[2].children[0].disabled, true);
});

test('up, down and removal update the transmitted file order', () => {
    const ui = setup();
    ui.select([file('1.png'), file('2.png'), file('3.png')]);
    ui.click(2, 0);
    assert.deepEqual(ui.names(), ['1.png', '3.png', '2.png']);
    ui.click(0, 1);
    assert.deepEqual(ui.names(), ['3.png', '1.png', '2.png']);
    ui.click(1, 2);
    assert.deepEqual(ui.names(), ['3.png', '2.png']);
    assert.deepEqual(ui.revoked, ['blob:1.png']);
});

test('adding more files preserves the manual order of earlier files', () => {
    const ui = setup();
    ui.select([file('1.png'), file('2.png')]);
    ui.click(0, 1);
    ui.select([file('10.png'), file('3.png')]);
    assert.deepEqual(ui.names(), ['2.png', '1.png', '3.png', '10.png']);
    ui.ids.sortPageFiles.dispatch('click');
    assert.deepEqual(ui.names(), ['1.png', '2.png', '3.png', '10.png']);
});

test('rejects invalid files while preserving the previously selected files', () => {
    const ui = setup();
    ui.select([file('1.png')]);
    ui.select([file('large.png', 5 * 1024 * 1024 + 1)]);
    assert.deepEqual(ui.names(), ['1.png']);
    assert.match(ui.ids.pageFilesError.textContent, /5 MB/);
    ui.select([file('bad.html', 100, 'text/html')]);
    assert.deepEqual(ui.names(), ['1.png']);
    assert.match(ui.ids.pageFilesError.textContent, /JPG/);
    ui.select(Array.from({ length: 51 }, (_, i) => file(i + '.png')));
    assert.deepEqual(ui.names(), ['1.png']);
    assert.match(ui.ids.pageFilesError.textContent, /50/);
    ui.select(Array.from({ length: 21 }, (_, i) => file(i + '.png', 5 * 1024 * 1024)));
    assert.deepEqual(ui.names(), ['1.png']);
    assert.match(ui.ids.pageFilesError.textContent, /100 MB/);
});

test('changing story resets the chapter and shows only its chapters', () => {
    const ui = setup();
    ui.ids.uploadStoryId.value = '1';
    ui.ids.uploadStoryId.dispatch('change');
    assert.deepEqual(ui.ids.uploadChapterId.options.map(option => option.value), ['', '11', '12']);
    ui.ids.uploadChapterId.value = '11';
    ui.ids.uploadStoryId.value = '2';
    ui.ids.uploadStoryId.dispatch('change');
    assert.equal(ui.ids.uploadChapterId.value, '');
    assert.deepEqual(ui.ids.uploadChapterId.options.map(option => option.value), ['', '21']);
    ui.ids.uploadStoryId.value = '3';
    ui.ids.uploadStoryId.dispatch('change');
    assert.equal(ui.ids.uploadChapterId.disabled, true);
    assert.match(ui.ids.chapterChoiceHelp.textContent, /chưa có chương/);
});

test('submits the preview order and blocks repeated submission', () => {
    const ui = setup();
    ui.select([file('2.png'), file('1.png')]);
    ui.click(0, 1);
    ui.ids.uploadChapterId.value = '11';
    ui.ids.createPagesForm.dispatch('submit');
    assert.deepEqual(ui.names(), ['2.png', '1.png']);
    assert.equal(ui.ids.uploadPagesButton.disabled, true);
    assert.equal(ui.ids.uploadPagesButton.textContent, 'Đang tải ảnh...');
    ui.window.dispatch('beforeunload');
    assert.equal(ui.revoked.length, 2);
});

test('does not enable upload until a chapter is selected', () => {
    const ui = setup();
    ui.select([file('1.png')]);
    assert.equal(ui.ids.uploadPagesButton.disabled, true);
    ui.ids.uploadStoryId.value = '1';
    ui.ids.uploadStoryId.dispatch('change');
    ui.ids.uploadChapterId.value = '11';
    ui.ids.uploadChapterId.dispatch('change');
    assert.equal(ui.ids.uploadPagesButton.disabled, false);
    ui.ids.uploadStoryId.value = '2';
    ui.ids.uploadStoryId.dispatch('change');
    assert.equal(ui.ids.uploadPagesButton.disabled, true);
});

test('restores story and chapter selections returned after a form error', () => {
    const ui = setup('1', '12');
    assert.equal(ui.ids.uploadStoryId.value, '1');
    assert.equal(ui.ids.uploadChapterId.value, '12');
    assert.deepEqual(ui.ids.uploadChapterId.options.map(option => option.value), ['', '11', '12']);
    ui.select([file('1.png')]);
    assert.equal(ui.ids.uploadPagesButton.disabled, false);
});
