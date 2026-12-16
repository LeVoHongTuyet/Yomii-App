document.addEventListener('DOMContentLoaded', function () {
    initializeTextareas();
    const modalId = document.body.dataset.openModal;
    const modal = modalId ? document.getElementById(modalId) : null;
    if (modal) bootstrap.Modal.getOrCreateInstance(modal).show();
});

function initializeTextareas() {
    document.querySelectorAll('textarea').forEach(function (input) {
        if (input.dataset.validationInitialized) return;
        input.dataset.validationInitialized = 'true';
        function validate() {
            input.setCustomValidity(input.required && input.value && !input.value.trim()
                ? 'Nội dung không được chỉ có khoảng trắng.' : '');
        }
        input.addEventListener('input', validate);
        input.form?.addEventListener('change', validate);
    });
}
document.addEventListener('admin:content-updated', initializeTextareas);

// Chặn ảnh quá 5 MB ngay ở form: server từ chối file lớn trước khi kịp hiện thông báo
document.addEventListener('change', function (event) {
    const input = event.target;
    const chapterImages = input.id === 'createChapterPageFiles';
    if (input.name !== 'coverFile' && input.name !== 'pageFile' && !chapterImages) return;
    const tooLarge = Array.from(input.files).some(function (file) { return file.size > 5 * 1024 * 1024; });
    const tooMany = input.files.length > 50;
    input.setCustomValidity(tooLarge ? 'Ảnh không được lớn hơn 5 MB.' : tooMany ? 'Mỗi lần chỉ tải tối đa 50 ảnh.' : '');
    if (tooLarge || tooMany) input.reportValidity();
});
