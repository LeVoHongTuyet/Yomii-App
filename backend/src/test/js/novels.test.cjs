const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/novels.js'), 'utf8');

class Element {
    constructor(value = '') {
        this.value = value;
        this.events = {};
        this.hidden = false;
        this.disabled = false;
        this.required = false;
    }
    addEventListener(event, handler) { this.events[event] = handler; }
    change(value) { this.value = value; this.events.change(); }
}

function chapterForm(type, published = 'true') {
    const content = new Element('Nội dung đã nhập');
    const group = new Element(); group.querySelector = () => content;
    const story = new Element(); story.selectedOptions = [{ dataset: { storyType: type } }];
    const fields = {
        '[name="storyId"]': story,
        '[data-novel-content]': group,
        '[name="published"]': new Element(published)
    };
    return { dataset: {}, fields, content, querySelector: selector => fields[selector] };
}

function run(chapters = []) {
    vm.runInNewContext(source, {
        document: { addEventListener() {}, querySelectorAll: () => chapters }
    });
}

test('chapter text follows selected story type and publishing state', () => {
    const form = chapterForm('NOVEL');
    run([form]);
    assert.equal(form.content.disabled, false);
    assert.equal(form.content.required, true);
    form.fields['[name="published"]'].change('false');
    assert.equal(form.content.required, false);
    form.fields['[name="storyId"]'].selectedOptions = [{ dataset: { storyType: 'COMIC' } }];
    form.fields['[name="storyId"]'].change('2');
    assert.equal(form.content.disabled, true);
    assert.equal(form.fields['[data-novel-content]'].hidden, true);
    assert.equal(form.content.value, 'Nội dung đã nhập');
});

test('each modal updates independently', () => {
    const comicChapter = chapterForm('COMIC');
    const novelChapter = chapterForm('NOVEL');
    run([comicChapter, novelChapter]);
    assert.equal(comicChapter.content.disabled, true);
    assert.equal(novelChapter.content.disabled, false);
});
