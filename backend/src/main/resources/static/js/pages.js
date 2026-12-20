// Chọn chương theo truyện và sắp thứ tự ảnh trước khi gửi form
const storySelect = document.getElementById('uploadStoryId');
const chapterSelect = document.getElementById('uploadChapterId');
const chapterOptions = document.getElementById('uploadChapterOptions');

function fillChapterOptions() {
        chapterSelect.replaceChildren();
        const placeholder = document.createElement('option');
        placeholder.value = '';
        placeholder.textContent = 'Chọn chương truyện';
        placeholder.disabled = true;
        placeholder.selected = true;
        chapterSelect.append(placeholder);
        chapterOptions.content.querySelectorAll('option').forEach(function (option) {
            if (option.dataset.storyId === storySelect.value) {
                chapterSelect.append(option.cloneNode(true));
            }
        });
        chapterSelect.disabled = chapterSelect.options.length === 1;
        document.getElementById('chapterChoiceHelp').textContent = chapterSelect.disabled
            ? 'Truyện này chưa có chương. Hãy thêm chương trước.'
            : 'Chỉ hiển thị chương thuộc truyện đã chọn.';
        updateUploadButton();
}

if (storySelect && chapterSelect && chapterOptions) {
    storySelect.addEventListener('change', fillChapterOptions);
    chapterSelect.addEventListener('change', updateUploadButton);
}

const uploadForm = document.getElementById('createPagesForm');
const fileInput = document.getElementById('pageFiles');
const preview = document.getElementById('pageFilesPreview');
const countLabel = document.getElementById('pageFilesCount');
const summary = document.getElementById('pageFilesSummary');
const errorBox = document.getElementById('pageFilesError');
const uploadButton = document.getElementById('uploadPagesButton');
const sortButton = document.getElementById('sortPageFiles');
let selectedImages = [];

function compareNames(first, second) {
    return first.file.name.localeCompare(second.file.name, undefined, { numeric: true, sensitivity: 'base' });
}

function showFileError(message) {
    errorBox.textContent = message;
    errorBox.hidden = !message;
}

// Gán lại FileList để thứ tự gửi lên đúng như danh sách xem trước
function syncFiles() {
    const transfer = new DataTransfer();
    selectedImages.forEach(function (image) { transfer.items.add(image.file); });
    fileInput.files = transfer.files;
}

function updateUploadButton() {
    uploadButton.disabled = selectedImages.length === 0
        || (chapterSelect && (chapterSelect.disabled || !chapterSelect.value));
}

function renderImages() {
    preview.replaceChildren();
    selectedImages.forEach(function (image, index) {
        const row = document.createElement('li');
        row.className = 'list-group-item d-flex align-items-center gap-3';
        const thumbnail = document.createElement('img');
        thumbnail.src = image.url;
        thumbnail.alt = 'Ảnh ' + (index + 1);
        thumbnail.style.cssText = 'width:54px;height:72px;object-fit:contain;flex-shrink:0;';
        const name = document.createElement('span');
        name.className = 'flex-grow-1 text-break small';
        name.textContent = image.file.name;
        const controls = document.createElement('div');
        controls.className = 'd-flex gap-1';
        const up = document.createElement('button');
        up.type = 'button';
        up.className = 'btn btn-sm btn-light border';
        up.textContent = '↑';
        up.setAttribute('aria-label', 'Đưa ảnh lên');
        up.disabled = index === 0;
        up.addEventListener('click', function () {
            const previous = selectedImages[index - 1];
            selectedImages[index - 1] = image;
            selectedImages[index] = previous;
            syncFiles();
            renderImages();
        });
        const down = document.createElement('button');
        down.type = 'button';
        down.className = 'btn btn-sm btn-light border';
        down.textContent = '↓';
        down.setAttribute('aria-label', 'Đưa ảnh xuống');
        down.disabled = index === selectedImages.length - 1;
        down.addEventListener('click', function () {
            const next = selectedImages[index + 1];
            selectedImages[index + 1] = image;
            selectedImages[index] = next;
            syncFiles();
            renderImages();
        });
        const remove = document.createElement('button');
        remove.type = 'button';
        remove.className = 'btn btn-sm btn-outline-danger';
        remove.textContent = 'Bỏ';
        remove.addEventListener('click', function () {
            URL.revokeObjectURL(image.url);
            selectedImages.splice(index, 1);
            showFileError('');
            syncFiles();
            renderImages();
        });
        controls.append(up, down, remove);
        row.append(thumbnail, name, controls);
        preview.append(row);
    });
    const totalSize = selectedImages.reduce(function (sum, image) { return sum + image.file.size; }, 0);
    countLabel.textContent = selectedImages.length
        ? selectedImages.length + ' ảnh — ' + (totalSize / 1024 / 1024).toFixed(1) + ' MB'
        : '';
    summary.hidden = selectedImages.length === 0;
    uploadButton.textContent = selectedImages.length ? 'Tải lên ' + selectedImages.length + ' ảnh' : 'Tải ảnh lên';
    updateUploadButton();
    sortButton.disabled = selectedImages.length < 2;
}

fileInput.addEventListener('change', function () {
    const files = Array.from(fileInput.files);
    let message = '';
    const existingSize = selectedImages.reduce(function (sum, image) { return sum + image.file.size; }, 0);
    const newSize = files.reduce(function (sum, file) { return sum + file.size; }, 0);
    if (selectedImages.length + files.length > 50) {
        message = 'Mỗi lần chỉ tải tối đa 50 ảnh.';
    } else if (existingSize + newSize > 100 * 1024 * 1024) {
        message = 'Tổng dung lượng không được quá 100 MB.';
    }
    for (const file of files) {
        if (message) break;
        if (!file.size) {
            message = file.name + ': file ảnh trống.';
        } else if (file.size > 5 * 1024 * 1024) {
            message = file.name + ': ảnh lớn hơn 5 MB.';
        } else if (!['image/jpeg', 'image/png'].includes(file.type)
                && !(file.type === '' && /\.(jpg|jpeg|png)$/i.test(file.name))) {
            message = file.name + ': chỉ chọn ảnh JPG hoặc PNG.';
        }
    }
    if (message) {
        showFileError(message);
        syncFiles();
        return;
    }
    const additions = files.map(function (file) { return { file: file, url: URL.createObjectURL(file) }; });
    additions.sort(compareNames);
    selectedImages = selectedImages.concat(additions);
    showFileError('');
    syncFiles();
    renderImages();
});

sortButton.addEventListener('click', function () {
    selectedImages.sort(compareNames);
    syncFiles();
    renderImages();
});

uploadForm.addEventListener('submit', function (event) {
    if (chapterSelect && (chapterSelect.disabled || !chapterSelect.value)) {
        event.preventDefault();
        showFileError('Vui lòng chọn truyện và chương truyện.');
        return;
    }
    if (!selectedImages.length) {
        event.preventDefault();
        showFileError('Vui lòng chọn ảnh.');
        return;
    }
    syncFiles();
    uploadButton.disabled = true;
    uploadButton.textContent = 'Đang tải ảnh...';
});

window.addEventListener('beforeunload', function () {
    selectedImages.forEach(function (image) { URL.revokeObjectURL(image.url); });
});

// Giữ lựa chọn truyện/chương khi server trả lại form có lỗi
if (storySelect && chapterSelect && chapterOptions && storySelect.value) {
    fillChapterOptions();
    if (chapterSelect.dataset.selectedChapter) {
        chapterSelect.value = chapterSelect.dataset.selectedChapter;
    }
    updateUploadButton();
}

// Chọn chương ở ô "Chuyển tới chương" thì mở luôn, không cần bấm "Mở"
document.querySelectorAll('[data-chapter-jump] select').forEach(function (select) {
    select.addEventListener('change', function () {
        select.form.requestSubmit();
    });
});
