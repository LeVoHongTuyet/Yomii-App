// Nút "AI gợi ý" trên trang quản trị (AA2-AA5). AI chỉ gợi ý, người dùng vẫn tự bấm lưu/duyệt.
// Kết quả AI luôn gắn bằng textContent, không chèn HTML.
(function () {
  const meta = (name) => document.querySelector(`meta[name="${name}"]`)?.content;
  const base = (meta('app_base') || '/').replace(/\/$/, '');

  async function post(path, body) {
    const headers = { 'Content-Type': 'application/json', Accept: 'application/json' };
    const header = meta('_csrf_header');
    if (header) headers[header] = meta('_csrf');
    let response;
    try {
      response = await fetch(base + path, { method: 'POST', headers, body: JSON.stringify(body || {}) });
    } catch {
      throw new Error('Không kết nối được máy chủ.');
    }
    const data = await response.json().catch(() => null);
    if (!response.ok) throw new Error(data?.message || data?.error || (response.status === 403 ? 'Bạn không có quyền dùng chức năng này.' : 'AI chưa trả lời được, thử lại sau nhé.'));
    return data;
  }

  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  }

  function busy(button, on, label) {
    if (on) {
      button.dataset.label = button.innerHTML;
      button.disabled = true;
      button.replaceChildren(el('span', 'spinner-border spinner-border-sm me-1'), document.createTextNode(label || 'AI đang xử lý…'));
    } else {
      button.disabled = false;
      if (button.dataset.label) button.innerHTML = button.dataset.label;
    }
  }

  function show(box, nodes) {
    // Cột Thao tác trong bảng đặt nowrap: cho kết quả AI tự xuống dòng
    box.style.whiteSpace = 'normal';
    box.style.minWidth = '16rem';
    box.replaceChildren(...nodes);
  }

  function error(box, message) {
    show(box, [el('div', 'text-danger', message)]);
  }

  async function run(button, box, work) {
    busy(button, true);
    try {
      await work();
    } catch (e) {
      error(box, e.message);
    } finally {
      busy(button, false);
    }
  }

  // AA2: gợi ý mô tả và thể loại trong form thêm/sửa truyện
  async function story(button) {
    const form = button.closest('form');
    const box = button.parentElement.querySelector('[data-ai-status]');
    const field = (name) => form.querySelector(`[name="${name}"]`);
    await run(button, box, async () => {
      const result = await post('/admin/ai/content/story', {
        storyId: button.dataset.storyId ? Number(button.dataset.storyId) : null,
        title: field('title')?.value, authorName: field('authorName')?.value,
        type: field('type')?.value, description: field('description')?.value,
      });
      const area = field('description');
      if (area && result.description) {
        area.value = result.description;
        area.dispatchEvent(new Event('input', { bubbles: true }));
      }
      result.categoryIds.forEach((id) => {
        const box = form.querySelector(`input[name="categoryIds"][value="${id}"]`);
        if (box) box.checked = true;
      });
      const parts = [el('div', 'text-success', 'Đã điền mô tả' + (result.categoryNames.length ? ' và chọn thể loại: ' + result.categoryNames.join(', ') : '') + '. Xem lại rồi bấm Lưu.')];
      if (result.tags.length) parts.push(el('div', 'text-secondary', 'Tag gợi ý: ' + result.tags.join(', ')));
      show(box, parts);
    });
  }

  // AA3: kiểm tra chương trước khi đăng
  async function chapter(button) {
    const form = button.closest('form');
    const box = button.parentElement.querySelector('[data-ai-result]');
    const field = (name) => form.querySelector(`[name="${name}"]`);
    await run(button, box, async () => {
      const result = await post('/admin/ai/content/chapter', {
        storyId: Number(field('storyId')?.value) || null,
        chapterId: button.dataset.chapterId ? Number(button.dataset.chapterId) : null,
        chapterNumber: Number(field('chapterNumber')?.value) || null,
        content: field('content')?.value,
      });
      const names = { spelling: 'Chính tả', repeat: 'Lặp', mismatch: 'Nhầm chương', short: 'Quá ngắn', other: 'Khác' };
      const nodes = [el('div', result.issues.length ? 'fw-semibold text-warning-emphasis' : 'fw-semibold text-success', result.summary)];
      if (result.issues.length) {
        const list = el('ul', 'mb-0 mt-1 ps-3');
        result.issues.forEach((issue) => {
          const item = el('li', 'mb-1');
          item.append(el('span', 'badge badge-soft-warning me-1', names[issue.type] || issue.type || 'Khác'), el('span', null, issue.text));
          if (issue.suggestion) item.append(el('div', 'text-secondary', '→ ' + issue.suggestion));
          list.append(item);
        });
        nodes.push(list);
      }
      show(box, nodes);
    });
  }

  // AA4: tóm tắt báo cáo vi phạm / khiếu nại nạp xu và gợi ý cách xử lý
  async function advise(button, path) {
    const form = button.closest('form');
    const box = form.querySelector('[data-ai-result]');
    await run(button, box, async () => {
      const result = await post(path + button.dataset.id);
      const nodes = [el('div', null, result.summary)];
      const verdict = el('div', 'mt-1');
      verdict.append(el('span', 'badge badge-soft-primary me-1', 'Gợi ý: ' + result.actionLabel), el('span', 'text-secondary', result.reason));
      nodes.push(verdict);
      const note = form.querySelector('input[name="resolution"], input[name="reason"]');
      const fill = result.reply || result.reason;
      if (note && fill) {
        const use = el('button', 'btn btn-link btn-sm p-0 mt-1', result.reply ? 'Dùng câu trả lời gợi ý' : 'Dùng làm ghi chú');
        use.type = 'button';
        use.addEventListener('click', () => { note.value = fill.slice(0, 255); note.focus(); });
        if (result.reply) nodes.push(el('div', 'text-secondary fst-italic mt-1', '“' + result.reply + '”'));
        nodes.push(use);
      }
      show(box, nodes);
    });
  }

  // AA5: báo cáo tuần trên dashboard
  // AI xem ảnh bìa truyện tác giả gửi duyệt
  async function cover(button) {
    const box = button.parentElement.querySelector('[data-ai-result]');
    await run(button, box, async () => {
      const result = await post('/admin/ai/content/cover/' + encodeURIComponent(button.dataset.storyId));
      const tone = { ok: ['text-success', 'Ảnh bìa ổn'], review: ['text-warning-emphasis', 'Nên xem lại'], reject: ['text-danger', 'Nên từ chối'] }[result.verdict]
        || ['text-warning-emphasis', 'Nên xem lại'];
      const nodes = [el('div', 'fw-semibold ' + tone[0], tone[1])];
      if (result.summary) nodes.push(el('div', 'text-secondary', result.summary));
      if (result.issues?.length) {
        const list = el('ul', 'mb-0 ps-3');
        result.issues.forEach((issue) => list.append(el('li', null, issue)));
        nodes.push(list);
      }
      nodes.push(el('div', 'text-secondary fst-italic mt-1', 'AI chỉ gợi ý, bạn vẫn tự quyết định duyệt.'));
      show(box, nodes);
    });
  }

  async function weekly(button) {
    const box = button.closest('.card-body').querySelector('[data-ai-result]');
    await run(button, box, async () => {
      const result = await post('/admin/ai/weekly');
      const nodes = [el('p', 'mb-2', result.text)];
      const list = el('dl', 'row small text-secondary mb-0');
      Object.entries(result.numbers).forEach(([label, value]) => {
        list.append(el('dt', 'col-sm-5 fw-normal', label), el('dd', 'col-sm-7 mb-1', value));
      });
      nodes.push(list);
      show(box, nodes);
    });
  }

  document.addEventListener('click', (event) => {
    const button = event.target.closest('[data-ai-story],[data-ai-chapter],[data-ai-cover],[data-ai-report],[data-ai-complaint],[data-ai-weekly]');
    if (!button || button.disabled) return;
    event.preventDefault();
    if (button.hasAttribute('data-ai-story')) story(button);
    else if (button.hasAttribute('data-ai-chapter')) chapter(button);
    else if (button.hasAttribute('data-ai-cover')) cover(button);
    else if (button.hasAttribute('data-ai-report')) advise(button, '/admin/ai/reports/');
    else if (button.hasAttribute('data-ai-complaint')) advise(button, '/admin/ai/complaints/');
    else weekly(button);
  });
})();
