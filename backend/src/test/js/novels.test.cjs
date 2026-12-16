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

function storyForm(type, mode, published = 'true') {
    const content = new Element('Dòng 1\nDòng 2');
    const group = new Element(); group.querySelector = () => content;
    const fields = {
        '[data-story-type]': new Element(type),
        '[data-has-chapters]': new Element(mode),
        '[data-chapter-mode]': new Element(),
        '[data-story-content]': group,
        '[name="published"]': new Element(published)
    };
    return { dataset: {}, fields, content, querySelector: selector => fields[selector] };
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

function run(stories = [], chapters = []) {
    vm.runInNewContext(source, {
        document: { addEventListener() {}, querySelectorAll: selector => selector === 'form[data-story-format]' ? stories : chapters }
    });
}

test('standalone novel restores saved text and requires it only when published', () => {
    const form = storyForm('NOVEL', 'false');
    run([form]);
    assert.equal(form.fields['[data-story-content]'].hidden, false);
    assert.equal(form.content.disabled, false);
    assert.equal(form.content.required, true);
    form.fields['[name="published"]'].change('false');
    assert.equal(form.content.required, false);
    assert.equal(form.content.value, 'Dòng 1\nDòng 2');
});

test('switching to chaptered novel or comic disables whole-story text without erasing input', () => {
    const form = storyForm('NOVEL', 'false');
    run([form]);
    form.fields['[data-has-chapters]'].change('true');
    assert.equal(form.content.disabled, true);
    assert.equal(form.content.required, false);
    form.fields['[data-has-chapters]'].change('false');
    assert.equal(form.content.disabled, false);
    form.fields['[data-story-type]'].change('COMIC');
    assert.equal(form.fields['[data-chapter-mode]'].hidden, true);
    assert.equal(form.fields['[data-has-chapters]'].value, 'true');
    assert.equal(form.content.disabled, true);
    assert.equal(form.content.required, false);
    assert.equal(form.content.value, 'Dòng 1\nDòng 2');
});

test('chapter text follows selected story type and publishing state', () => {
    const form = chapterForm('NOVEL');
    run([], [form]);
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
    const create = storyForm('COMIC', 'true');
    const edit = storyForm('NOVEL', 'false');
    const comicChapter = chapterForm('COMIC');
    const novelChapter = chapterForm('NOVEL');
    run([create, edit], [comicChapter, novelChapter]);
    assert.equal(create.content.disabled, true);
    assert.equal(edit.content.disabled, false);
    assert.equal(comicChapter.content.disabled, true);
    assert.equal(novelChapter.content.disabled, false);
});
