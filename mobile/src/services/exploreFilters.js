// GM16: bộ lọc Khám phá. Hàm thuần để kiểm thử.
export const STATUS_OPTIONS = [
  { label: 'Mọi trạng thái', value: '' },
  { label: 'Đang ra', value: 'Đang cập nhật' },
  { label: 'Hoàn thành', value: 'Hoàn thành' },
];

export const LENGTH_OPTIONS = [
  { label: 'Mọi độ dài', min: '', max: '' },
  { label: 'Dưới 20 chương', min: '', max: 19 },
  { label: '20–100 chương', min: 20, max: 100 },
  { label: 'Trên 100 chương', min: 101, max: '' },
];

export const SORT_OPTIONS = [
  { label: 'Mới nhất', value: 'new' },
  { label: 'Mới cập nhật', value: 'updated' },
  { label: 'Xem nhiều', value: 'views' },
  { label: 'Đánh giá cao', value: 'rating' },
];

// Bật/tắt một thể loại trong danh sách đã chọn
export function toggleCategory(selected, id) {
  return selected.includes(id) ? selected.filter((x) => x !== id) : [...selected, id];
}

// Đổi lựa chọn trên màn hình thành tham số gửi server
export function exploreQuery({ keyword = '', typeFilter = {}, categories = [], status = '', length = 0, sort = 'new' }) {
  const range = LENGTH_OPTIONS[length] || LENGTH_OPTIONS[0];
  return {
    keyword,
    ...typeFilter,
    categories: categories.length ? [...categories].sort((a, b) => a - b).join(',') : '',
    status,
    minChapters: range.min,
    maxChapters: range.max,
    sort,
  };
}

// Số bộ lọc đang bật (không tính từ khóa, loại truyện, cách sắp xếp)
export function activeFilterCount({ categories = [], status = '', length = 0 }) {
  return categories.length + (status ? 1 : 0) + (length ? 1 : 0);
}
