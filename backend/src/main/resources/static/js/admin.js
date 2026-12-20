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
    const files = Array.from(input.files);
    const tooLarge = files.some(function (file) { return file.size > 5 * 1024 * 1024; });
    const tooMany = files.length > 50;
    // Server nhận tối đa 110 MB mỗi lần gửi, chừa chỗ cho các ô khác của form (Q6)
    const totalSize = files.reduce(function (sum, file) { return sum + file.size; }, 0);
    const tooBig = totalSize > 100 * 1024 * 1024;
    input.setCustomValidity(tooLarge ? 'Ảnh không được lớn hơn 5 MB.'
        : tooMany ? 'Mỗi lần chỉ tải tối đa 50 ảnh.'
        : tooBig ? 'Tổng dung lượng ảnh không được quá 100 MB (đang chọn ' + (totalSize / 1024 / 1024).toFixed(1)
            + ' MB). Hãy tạo chương với ít ảnh hơn rồi thêm ảnh ở trang Trang truyện.'
        : '');
    if (tooLarge || tooMany || tooBig) input.reportValidity();
});
