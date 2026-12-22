// Các mục "Xem tất cả" trên Trang chủ, mở thành trang riêng /browse/[section].
const titles = { popular: 'Thịnh hành', updates: 'Mới cập nhật', picks: 'Có thể bạn sẽ thích' };

export function sectionTitle(section) {
  return titles[section] || titles.popular;
}

export function browseRoute(section, type = '') {
  return { pathname: '/browse/[section]', params: { section: titles[section] ? section : 'popular', type } };
}
