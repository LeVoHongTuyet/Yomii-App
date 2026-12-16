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
