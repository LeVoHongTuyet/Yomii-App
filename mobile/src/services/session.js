// Hỏi server xem token còn dùng được không. Chỉ 401 mới là hết hạn;
// mất mạng, quá giờ hay lỗi 5xx thì chưa kết luận được, phải giữ phiên đăng nhập.
export async function checkSession(getProfile, token) {
  try {
    return { status: 'valid', user: await getProfile(token) };
  } catch (e) {
    return e.status === 401 ? { status: 'expired' } : { status: 'unreachable', error: e.message };
  }
}

// Hồ sơ lưu trên máy có thể trống (bản app cũ) hoặc hỏng
export function parseProfile(text) {
  try {
    const user = JSON.parse(text);
    return user?.id && user.username ? user : null;
  } catch {
    return null;
  }
}
