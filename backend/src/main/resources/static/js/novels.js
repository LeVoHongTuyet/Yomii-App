// Xếp ảnh theo tên (1, 2, ... 10) rồi hiện ảnh thu nhỏ theo đúng thứ tự sẽ tải lên
function previewImages(group) {
    const input = group.querySelector('input');
    const preview = group.querySelector('[data-image-preview]');
    input.addEventListener('change', function () {
        const files = Array.from(input.files).sort(function (a, b) {
            return a.name.localeCompare(b.name, undefined, { numeric: true, sensitivity: 'base' });
        });
        const sorted = new DataTransfer();
        files.forEach(function (file) { sorted.items.add(file); });
        input.files = sorted.files;
        preview.replaceChildren();
        files.forEach(function (file, index) {
            const item = document.createElement('figure');
            item.className = 'm-0 text-center small';
            const image = document.createElement('img');
            image.className = 'chapter-preview';
            image.alt = file.name;
            image.src = URL.createObjectURL(file);
            image.onload = function () { URL.revokeObjectURL(image.src); };
            const caption = document.createElement('figcaption');
            caption.textContent = 'Trang ' + (index + 1);
            item.append(image, caption);
            preview.append(item);
        });
    });
}

function initializeNovelForms() {
document.querySelectorAll('form[data-chapter-content]').forEach(function (form) {
    if (form.dataset.contentInitialized) return;
    form.dataset.contentInitialized = 'true';
    const story = form.querySelector('[name="storyId"]');
    const number = form.querySelector("#createChapterchapterNumber");
    if (number) {
        story.addEventListener("change", function () {
            number.value = story.selectedOptions[0]?.dataset.nextNumber || "";
        });
    }
    const group = form.querySelector('[data-novel-content]');
    const content = group.querySelector('textarea');
    const published = form.querySelector('[name="published"]');
    const images = form.querySelector('[data-comic-images]');
    if (images) previewImages(images);

    function update() {
        const option = story.selectedOptions[0];
        const novel = option && option.dataset.storyType === 'NOVEL';
        group.hidden = !novel;
        content.disabled = !novel;
        content.required = novel && published.value === 'true';
        if (images) {
            const comic = Boolean(option) && option.dataset.storyType === 'COMIC';
            images.hidden = !comic;
            images.querySelector('input').disabled = !comic;
        }
    }

    story.addEventListener('change', update);
    published.addEventListener('change', update);
    update();
});

}
initializeNovelForms();
document.addEventListener('admin:content-updated', initializeNovelForms);
