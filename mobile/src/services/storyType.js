// Tên loại truyện dùng chung cho mọi màn hình, giống tên trong trang quản trị
export const storyTypes = { COMIC: 'Truyện tranh', NOVEL: 'Truyện chữ' };

export function storyTypeName(type) {
  return storyTypes[type] || storyTypes.COMIC;
}
