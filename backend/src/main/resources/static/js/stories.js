function initializeStoryCategories() {
document.querySelectorAll('[data-category-picker]').forEach(function (picker) {
    if (picker.dataset.initialized) return;
    picker.dataset.initialized = 'true';
    const search = picker.querySelector('[data-category-search]');
    const options = Array.from(picker.querySelectorAll('[data-category-option]'));
    const empty = picker.querySelector('[data-category-no-results]');
    const normalize = function (value) {
        return value.toLocaleLowerCase('vi').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd').trim();
    };
    const validate = function () {
        search.setCustomValidity(picker.querySelector('input[name="categoryIds"]:checked')
            ? '' : 'Vui lòng chọn ít nhất một thể loại.');
    };
    search.addEventListener('input', function () {
        const query = normalize(search.value);
        options.forEach(function (option) {
            option.hidden = !normalize(option.textContent).includes(query);
        });
        empty.hidden = !query || options.some(function (option) { return !option.hidden; });
    });
    picker.addEventListener('change', validate);
    validate();
});

}
initializeStoryCategories();
document.addEventListener('admin:content-updated', initializeStoryCategories);
