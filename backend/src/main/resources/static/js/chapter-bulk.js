// GA22: chọn nhiều chương để lên lịch đăng hàng loạt
(function () {
  const items = Array.from(document.querySelectorAll('[data-bulk-item]'));
  const all = document.getElementById('bulkAll');
  const count = document.getElementById('bulkCount');
  const open = document.getElementById('bulkOpen');
  const summary = document.getElementById('bulkSummary');
  if (!items.length || !count || !open) return;

  function update() {
    const picked = items.filter((box) => box.checked).length;
    count.textContent = picked ? 'Đã chọn ' + picked + ' chương' : 'Chưa chọn chương nào';
    open.disabled = picked === 0;
    if (summary) summary.textContent = 'Áp dụng cho ' + picked + ' chương đã chọn, theo thứ tự số chương.';
    if (all) {
      all.checked = picked === items.length;
      all.indeterminate = picked > 0 && picked < items.length;
    }
  }

  items.forEach((box) => box.addEventListener('change', update));
  if (all) all.addEventListener('change', () => {
    items.forEach((box) => { box.checked = all.checked; });
    update();
  });
  update();
})();
