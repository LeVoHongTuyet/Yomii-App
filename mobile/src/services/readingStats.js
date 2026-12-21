// SecureStore chỉ hợp với giá trị nhỏ (khoảng 2 KB) nên không giữ được mọi ngày đã đọc.
// Độ dài chuỗi ngày được lưu riêng trong streak: { end: 'YYYY-MM-DD', count }.
const KEEP_DAYS = 60;

export function dayKey(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

export function addDays(date, days) {
  const next = new Date(date);
  next.setDate(next.getDate() + days);
  return next;
}

// Đếm lùi từ một ngày, dùng cho dữ liệu cũ chưa có streak hoặc khi đồng hồ máy bị chỉnh
function countBack(days, day) {
  let count = 0;
  while (days[dayKey(day)]) {
    count++;
    day = addDays(day, -1);
  }
  return count;
}

// Chuỗi ngày liên tiếp có đọc; hôm nay chưa đọc thì tính tới hôm qua
export function currentStreak({ days, streak }, now) {
  const today = dayKey(now);
  const yesterday = addDays(now, -1);
  if (streak && (streak.end === today || (streak.end === dayKey(yesterday) && !days[today]))) return streak.count;
  return countBack(days, days[today] ? now : yesterday);
}

export function addReading(stats, seconds, now) {
  const today = dayKey(now);
  const days = { ...stats.days, [today]: (stats.days[today] || 0) + seconds };
  // Ngày đầu tiên đọc hôm nay thì nối thêm vào chuỗi tính tới hôm qua
  const count = currentStreak(stats, now) + (stats.days[today] ? 0 : 1);
  const kept = Object.keys(days).sort().slice(-KEEP_DAYS);
  return {
    total: stats.total + seconds,
    days: Object.fromEntries(kept.map((day) => [day, days[day]])),
    streak: { end: today, count },
  };
}
