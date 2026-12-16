function initializeNovelForms() {
// Nội dung chữ nằm ở truyện liền mạch hoặc ở từng chương tiểu thuyết.
document.querySelectorAll('form[data-story-format]').forEach(function (form) {
    if (form.dataset.formatInitialized) return;
    form.dataset.formatInitialized = 'true';
    const type = form.querySelector('[data-story-type]');
    const mode = form.querySelector('[data-has-chapters]');
    const modeGroup = form.querySelector('[data-chapter-mode]');
    const contentGroup = form.querySelector('[data-story-content]');
    const content = contentGroup.querySelector('textarea');
    const published = form.querySelector('[name="published"]');

    function update() {
        const novel = type.value === 'NOVEL';
        modeGroup.hidden = !novel;
        if (!novel) mode.value = 'true';
        const standalone = novel && mode.value === 'false';
        contentGroup.hidden = !standalone;
        content.disabled = !standalone;
        content.required = standalone && published.value === 'true';
    }

    type.addEventListener('change', update);
    mode.addEventListener('change', update);
    published.addEventListener('change', update);
    update();
});

document.querySelectorAll('form[data-chapter-content]').forEach(function (form) {
    if (form.dataset.contentInitialized) return;
    form.dataset.contentInitialized = 'true';
    const story = form.querySelector('[name="storyId"]');
    const group = form.querySelector('[data-novel-content]');
    const content = group.querySelector('textarea');
    const published = form.querySelector('[name="published"]');

    function update() {
        const option = story.selectedOptions[0];
        const novel = option && option.dataset.storyType === 'NOVEL';
        group.hidden = !novel;
        content.disabled = !novel;
        content.required = novel && published.value === 'true';
    }

    story.addEventListener('change', update);
    published.addEventListener('change', update);
    update();
});

}
initializeNovelForms();
document.addEventListener('admin:content-updated', initializeNovelForms);
