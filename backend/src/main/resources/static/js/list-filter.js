// Ô tìm và phân trang cho các danh sách đã tải sẵn trên trang
(function () {
    function plain(text) {
        return text.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/gi, 'd').toLowerCase();
    }

    document.querySelectorAll('[data-list-filter]').forEach(function (list) {
        let items = Array.from(list.querySelectorAll('[data-filter-item]'));
        if (!items.length) {
            items = Array.from(list.querySelectorAll('tbody > tr')).filter(function (row) {
                return !row.querySelector('td[colspan]');
            });
        }
        if (!items.length) {
            // Không có gì để tìm thì ẩn luôn thanh công cụ đặt bên ngoài
            const outside = list.dataset.listToolbarTarget && document.querySelector(list.dataset.listToolbarTarget);
            if (outside) outside.closest(".card").hidden = true;
            return;
        }
        const pageSize = Number(list.dataset.pageSize) || items.length;
        let page = 0;

        const input = document.createElement('input');
        input.type = 'search';
        input.className = 'form-control';
        input.placeholder = list.dataset.listFilter;
        input.setAttribute('aria-label', list.dataset.listFilter);

        const pager = document.createElement('div');
        pager.className = 'd-flex align-items-center gap-2 small text-secondary';
        const previous = button('Trước', -1);
        const next = button('Sau', 1);
        const status = document.createElement('span');
        status.setAttribute('role', 'status');
        pager.append(status, previous, next);

        const toolbar = list.querySelector('[data-list-toolbar]')
            || (list.dataset.listToolbarTarget && document.querySelector(list.dataset.listToolbarTarget));
        const footer = list.querySelector('[data-list-footer]');
        if (toolbar) {
            // Ô tìm có icon kính lúp, đặt trong thanh công cụ của card
            const group = document.createElement('div');
            group.className = 'input-group list-search';
            group.innerHTML = '<span class="input-group-text bg-white"><i class="bi bi-search" aria-hidden="true"></i></span>';
            input.classList.add('border-start-0');
            group.append(input);
            toolbar.prepend(group);
            if (list.dataset.countLabel) {
                const count = document.createElement('span');
                count.className = 'small text-secondary ms-auto';
                count.textContent = items.length + ' ' + list.dataset.countLabel;
                toolbar.append(count);
            }
        } else {
            input.classList.add('mb-3');
            input.style.maxWidth = '360px';
            list.before(input);
        }
        if (footer) {
            footer.append(pager);
        } else {
            pager.classList.add('my-3');
            list.after(pager);
            if (list.classList.contains('card')) pager.classList.add('justify-content-end');
        }

        function button(label, step) {
            const control = document.createElement('button');
            control.type = 'button';
            control.className = 'btn btn-sm btn-light border';
            const arrow = document.createElement("i");
            arrow.className = "bi " + (step < 0 ? "bi-chevron-left" : "bi-chevron-right");
            arrow.setAttribute("aria-hidden", "true");
            const text = document.createElement("span");
            text.textContent = label;
            text.className = step < 0 ? "ms-1" : "me-1";
            if (step < 0) control.append(arrow, text); else control.append(text, arrow);
            control.addEventListener('click', function () {
                page += step;
                render();
            });
            return control;
        }

        function render() {
            const keyword = plain(input.value.trim());
            const found = items.filter(function (item) { return plain(item.textContent).includes(keyword); });
            const pages = Math.max(1, Math.ceil(found.length / pageSize));
            page = Math.min(Math.max(page, 0), pages - 1);
            const visible = found.slice(page * pageSize, (page + 1) * pageSize);
            items.forEach(function (item) { item.classList.toggle('d-none', !visible.includes(item)); });
            previous.hidden = next.hidden = pages === 1;
            previous.disabled = page === 0;
            next.disabled = page === pages - 1;
            status.textContent = found.length === 0 ? 'Không tìm thấy.'
                : pages > 1 ? 'Trang ' + (page + 1) + ' / ' + pages
                : keyword ? found.length + ' kết quả' : '';
        }

        input.addEventListener('input', function () {
            page = 0;
            render();
        });
        render();
    });
})();
