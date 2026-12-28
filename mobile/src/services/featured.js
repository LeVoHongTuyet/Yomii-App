// Truyện có ảnh bìa nhiều màu, kín khung, hợp làm banner ngang ở trang chủ (xếp theo thứ tự ưu tiên).
// Ảnh nền trắng trống, ảnh chụp hay truyện thử nghiệm thì không đưa vào đây.
export const bannerStoryIds = [39, 34, 37, 50, 52, 40, 46, 56, 32];

// Chọn truyện cho banner từ danh sách đang có: ưu tiên truyện trong bannerStoryIds,
// thiếu thì lấy thêm truyện có ảnh bìa theo thứ tự sẵn có (đã xếp theo lượt xem).
export function bannerStories(stories, count = 5) {
  const withCover = stories.filter((story) => story.coverImage);
  const byId = new Map(withCover.map((story) => [story.id, story]));
  const picked = bannerStoryIds.map((id) => byId.get(id)).filter(Boolean).slice(0, count);
  for (const story of withCover) {
    if (picked.length >= Math.min(count, 3)) break;
    if (!picked.includes(story)) picked.push(story);
  }
  return picked;
}
