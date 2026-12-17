// Chọn ảnh mới thì xem trước ngay, đóng form thì trả lại ảnh cũ
document.addEventListener('DOMContentLoaded', () => {
    const MAX = 5 * 1024 * 1024;
    document.querySelectorAll('[data-image-preview-input]').forEach(input => {
        const box = input.parentElement.querySelector('[data-image-preview]');
        if (!box) return;
        const original = box.innerHTML;
        let url = null;

        const reset = () => {
            if (url) URL.revokeObjectURL(url);
            url = null;
            box.innerHTML = original;
            input.classList.remove('is-invalid');
        };

        input.addEventListener('change', () => {
            reset();
            const file = input.files[0];
            if (!file) return;
            let error = '';
            if (!['image/jpeg', 'image/png'].includes(file.type)) error = 'Chỉ nhận ảnh JPG hoặc PNG.';
            else if (file.size > MAX) error = 'Ảnh lớn hơn 5 MB.';
            if (error) {
                input.value = '';
                input.classList.add('is-invalid');
                box.insertAdjacentHTML('beforeend', '<div class="small text-danger mb-2"></div>');
                box.lastElementChild.textContent = error;
                return;
            }
            url = URL.createObjectURL(file);
            const hasOld = box.querySelector('img') !== null;
            box.innerHTML = '';
            const wrap = document.createElement('div');
            wrap.className = 'image-preview-new';
            const img = document.createElement('img');
            img.src = url;
            img.alt = 'Ảnh mới';
            const tag = document.createElement('span');
            tag.className = 'badge badge-soft-primary';
            tag.textContent = hasOld ? 'Ảnh mới, chưa lưu' : 'Ảnh đã chọn, chưa lưu';
            const undo = document.createElement('button');
            undo.type = 'button';
            undo.className = 'btn btn-sm btn-light border';
            undo.innerHTML = '<i class="bi bi-arrow-counterclockwise" aria-hidden="true"></i><span class="ms-1"></span>';
            undo.lastElementChild.textContent = hasOld ? 'Giữ ảnh cũ' : 'Bỏ chọn';
            undo.addEventListener('click', () => { input.value = ''; reset(); });
            const bar = document.createElement('div');
            bar.className = 'd-flex align-items-center gap-2 mt-2';
            bar.append(tag, undo);
            wrap.append(img, bar);
            box.append(wrap);
        });

        const modal = input.closest('.modal');
        if (modal) modal.addEventListener('hidden.bs.modal', () => { input.value = ''; reset(); });
    });
});
