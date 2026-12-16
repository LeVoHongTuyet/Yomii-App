//search: tự tìm sau 300 ms, hủy yêu cầu cũ để kết quả luôn khớp từ khóa mới nhất.
(function () {
    const form = document.getElementById('storySearchForm');
    if (!form) return;
    const input = document.getElementById('storyKeyword');
    const clear = document.getElementById('clearStorySearch');
    const results = document.getElementById('storySearchResults');
    const modals = document.getElementById('storySearchModals');
    const status = document.getElementById('storySearchStatus');
    let timer;
    let request;
    let version = 0;

    async function search(currentVersion, pageUrl) {
        const controller = new AbortController();
        request = controller;
        const url = new URL(pageUrl || form.action);
        const keyword = input.value.trim();
        if (keyword) url.searchParams.set('keyword', keyword);
        const selects = form.querySelectorAll ? Array.from(form.querySelectorAll('select')) : [];
        selects.forEach(function (select) {
            if (select.value) url.searchParams.set(select.name, select.value);
        });
        status.textContent = 'Đang tìm…';
        results.setAttribute('aria-busy', 'true');
        try {
            const response = await fetch(url, { signal: controller.signal });
            if (!response.ok) throw new Error('Search failed');
            const html = new DOMParser().parseFromString(await response.text(), 'text/html');
            if (currentVersion !== version) return;
            const nextResults = html.getElementById('storySearchResults');
            const nextModals = html.getElementById('storySearchModals');
            if (!nextResults || !nextModals) throw new Error('Missing results');
            modals.querySelectorAll('.modal').forEach(function (modal) {
                bootstrap.Modal.getInstance(modal)?.dispose();
            });
            results.replaceChildren(...Array.from(nextResults.childNodes));
            modals.replaceChildren(...Array.from(nextModals.childNodes));
            document.dispatchEvent(new CustomEvent('admin:content-updated'));
            history.replaceState(null, '', url);
            status.textContent = keyword ? 'Đã cập nhật kết quả tìm kiếm.' : '';
        } catch (error) {
            if (error.name !== 'AbortError' && currentVersion === version) {
                status.textContent = 'Không thể tìm kiếm. Vui lòng thử gõ lại.';
            }
        } finally {
            if (currentVersion === version) results.removeAttribute('aria-busy');
        }
    }

    function schedule(immediate, pageUrl) {
        clearTimeout(timer);
        request?.abort();
        version += 1;
        clear.hidden = !input.value;
        const currentVersion = version;
        timer = setTimeout(function () { search(currentVersion, pageUrl); }, immediate ? 0 : 300);
    }
    results.addEventListener('click', function (event) {
        const link = event.target.closest('[data-story-page]');
        if (!link || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
        event.preventDefault();
        if (link.getAttribute('aria-disabled') !== 'true') schedule(true, link.href);
    });
    input.addEventListener('input', function (event) {
        if (!event.isComposing) schedule(false);
    });
    input.addEventListener('compositionend', function () { schedule(false); });
    form.addEventListener('change', function (event) {
        if (event.target.tagName === 'SELECT') schedule(true);
    });
    form.addEventListener('submit', function (event) {
        event.preventDefault();
        schedule(true);
    });
    clear.addEventListener('click', function (event) {
        event.preventDefault();
        input.value = '';
        if (form.querySelectorAll) form.querySelectorAll('select').forEach(function (select) { select.value = ''; });
        clear.hidden = true;
        input.focus();
        schedule(true);
    });
})();
