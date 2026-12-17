// Thêm chương vào truyện đã hoàn thành: hỏi lại trước khi lưu
document.addEventListener('DOMContentLoaded', () => {
    const form = document.querySelector('#createChapter form');
    if (!form) return;
    const select = form.querySelector('select[name="storyId"]');
    const confirmed = form.querySelector('[data-confirm-completed]');
    const main = form.querySelectorAll('[data-chapter-main]');
    const ask = form.querySelectorAll('[data-completed-confirm]');

    const show = asking => {
        main.forEach(el => { el.hidden = asking; });
        ask.forEach(el => { el.hidden = !asking; });
        if (asking) form.querySelector('[data-completed-ok]').focus();
    };

    form.addEventListener('submit', event => {
        const option = select.selectedOptions[0];
        if (option && option.dataset.storyStatus === 'Hoàn thành' && confirmed.value !== 'true') {
            event.preventDefault();
            form.querySelector('[data-completed-title]').textContent = '"' + option.textContent.trim() + '"';
            show(true);
        }
    });
    form.querySelector('[data-completed-back]').addEventListener('click', () => show(false));
    form.querySelector('[data-completed-ok]').addEventListener('click', () => {
        confirmed.value = 'true';
        form.requestSubmit();
    });
    // Đổi truyện hoặc đóng form thì phải xác nhận lại
    select.addEventListener('change', () => { confirmed.value = 'false'; });
    document.getElementById('createChapter').addEventListener('hidden.bs.modal', () => {
        confirmed.value = 'false';
        show(false);
        form.querySelector('input[name="reopenStory"][value="false"]').checked = true;
    });
});
