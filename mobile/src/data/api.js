import { File } from 'expo-file-system';
import * as SecureStore from 'expo-secure-store';
import { PermissionsAndroid, Platform } from 'react-native';

import { parseResponse } from '../services/apiResponse';

// Máy ảo Android gọi máy tính qua 10.0.2.2 (không dùng localhost)
const BASE_URL =
  process.env.EXPO_PUBLIC_API_URL || 'http://10.0.2.2:8080/yomiiapp/api/v1';

// Android 17 trở lên phải xin quyền mới gọi được máy trong mạng nội bộ
let permission;
function askLocalNetwork() {
  if (Platform.OS !== 'android' || Platform.Version < 37) return;
  if (/^https?:\/\/(localhost|127\.0\.0\.1)(:|\/|$)/i.test(BASE_URL)) return;
  permission ??= PermissionsAndroid.request('android.permission.ACCESS_LOCAL_NETWORK');
  return permission;
}

async function request(path, { method = 'GET', body, token, timeout } = {}) {
  await askLocalNetwork();
  // Quá 15 giây không trả lời thì báo lỗi thay vì quay mãi
  const controller = new AbortController();
  // Tải ảnh lên chậm hơn nên chờ lâu hơn
  const form = typeof FormData !== 'undefined' && body instanceof FormData;
  const timer = setTimeout(() => controller.abort(), timeout || (form ? 60000 : 15000));
  const headers = {};
  if (body && !form) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;
  let response;
  let text;
  try {
    response = await fetch(BASE_URL + path, {
      method,
      headers,
      body: form ? body : body ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });
    text = await response.text();
  } catch (e) {
    // Ghi lỗi gốc ra log của Expo để dễ tìm nguyên nhân
    console.warn('fetch lỗi', method, path, e);
    if (e?.name === 'AbortError') throw new Error('Server phản hồi quá lâu. Vui lòng thử lại.');
    throw new Error('Không kết nối được server. Kiểm tra backend đã chạy chưa.');
  } finally {
    clearTimeout(timer);
  }

  return parseResponse(response.status, text);
}

// sort: 'new' (mới nhất) hoặc 'views' (xem nhiều). Giá trị trống thì không gửi.
export function getStories(filters = {}) {
  const query = Object.entries({ sort: 'new', page: 0, size: 10, ...filters })
    .filter(([, value]) => value !== '' && value !== undefined)
    .map(([key, value]) => `${key}=${encodeURIComponent(value)}`)
    .join('&');
  // Mới cập nhật không kèm bộ lọc: theo chương mới đăng. Có bộ lọc (GM16) thì xếp theo ngày cập nhật truyện.
  const filtered = ['keyword', 'category', 'categories', 'status', 'hasChapters', 'minChapters', 'maxChapters']
    .some((k) => filters[k] !== undefined && filters[k] !== '');
  if (filters.sort === 'updated' && !filtered) {
    return request(`/stories/updates?${query}`).then(page => ({
      ...page,
      items: page.items.map(({ story, chapterNumber, updatedAt }) => ({ ...story, chapterNumber, updatedAt })),
    }));
  }
  return request(`/stories?${query}`);
}

export async function getLibraryBooks(ids) {
  const books = [];
  for (let i = 0; i < ids.length; i += 50) {
    const page = await request('/stories/library?ids=' + ids.slice(i, i + 50).join(','));
    books.push(...page);
  }
  return books;
}

export function getStory(id) {
  return request(`/stories/${id}`);
}

// Token của người đang đăng nhập, để server biết chương đọc sớm nào họ đã mở (TT3).
// AuthProvider cập nhật; chưa có (file vừa được nạp lại) thì đọc token đã lưu trên máy.
// Token hết hạn thì gọi lại như khách thay vì báo lỗi.
let readerToken;
export function setReaderToken(token) {
  readerToken = token || null;
}

async function asReader(path) {
  const token = readerToken !== undefined ? readerToken
    : await SecureStore.getItemAsync('yomii_token').catch(() => null);
  try {
    return await request(path, { token });
  } catch (e) {
    if (token && e.status === 401) return request(path);
    throw e;
  }
}

export function getChapters(storyId) {
  return asReader(`/stories/${storyId}/chapters`);
}

export function getChapter(id) {
  return asReader(`/chapters/${id}`);
}

// Ví xu (TT1–TT4)
export const getWallet = (token) => request('/wallet', { token });
export const startTopup = (token, packId, appReturn) =>
  request('/wallet/topups', { method: 'POST', token, body: { packId, appReturn } });
export const getTopup = (token, txnRef) => request(`/wallet/topups/${encodeURIComponent(txnRef)}`, { token });
export const getTransactions = (token, type) =>
  request('/wallet/transactions' + (type ? `?type=${type}` : ''), { token });
export const unlockChapter = (token, id) => request(`/chapters/${id}/unlock`, { method: 'POST', token });
// Điểm danh nhận xu (GM10)
export const getCheckIn = (token) => request('/wallet/checkin', { token });
export const checkIn = (token) => request('/wallet/checkin', { method: 'POST', token });

// Nhiệm vụ hằng ngày (GM12)
export const getMissions = (token) => request('/wallet/missions', { token });
export const claimMission = (token, key) => request(`/wallet/missions/${key}/claim`, { method: 'POST', token });
// Mã quà tặng (GM14)
export const redeemGiftCode = (token, code) => request('/wallet/gift-codes/redeem', { method: 'POST', token, body: { code } });
// Mở khóa trọn bộ (GM13)
export const getBundle = (token, storyId) => request(`/stories/${storyId}/unlock-all`, { token });
export const unlockBundle = (token, storyId, price) =>
  request(`/stories/${storyId}/unlock-all`, { method: 'POST', token, body: { price } });
// Khiếu nại nạp xu (GA16)
export const getComplaints = (token) => request('/wallet/complaints', { token });
export const sendComplaint = (token, txnRef, message) =>
  request('/wallet/complaints', { method: 'POST', token, body: { txnRef, message } });
// Trả lời, thích bình luận (GM15) và bình luận cuối chương (GM20)
export const getReplies = (token, commentId, page = 0) => request(`/comments/${commentId}/replies?page=${page}&size=20`, { token });
export const getChapterComments = (token, chapterId, page = 0, size = 10) =>
  request(`/chapters/${chapterId}/comments?page=${page}&size=${size}`, { token });
export const likeComment = (token, commentId, liked) =>
  request(`/comments/${commentId}/like`, { method: liked ? 'PUT' : 'DELETE', token });
// Đồng bộ dấu trang và chương đã đọc (GM17)
export const syncBookmarks = (token, items) => request('/profile/bookmarks', { method: 'PUT', token, body: { items } });
export const syncReadMarks = (token, storyId, chapterIds) =>
  request('/profile/read-marks', { method: 'PUT', token, body: { storyId, chapterIds } });
// Trang tác giả (GM18)
export const getAuthor = (token, name) => request(`/authors?name=${encodeURIComponent(name)}`, { token });
export const followAuthor = (token, name, follow) => (follow
  ? request('/profile/authors', { method: 'PUT', token, body: { name } })
  : request(`/profile/authors?name=${encodeURIComponent(name)}`, { method: 'DELETE', token }));
// Thành tích (GM19)
export const getAchievements = (token) => request('/profile/achievements', { token });
// AI1: tóm tắt vài chương gần nhất tính đến chương đang đọc (AI viết nên chờ lâu hơn)
export const getRecap = (token, chapterId) => request(`/profile/recap/${chapterId}`, { token, timeout: 45000 });
// AI2 hỏi đáp, AI5 nhân vật, AI4 giải nghĩa: chỉ dựa trên chương đã đọc tới
export const askChapter = (token, chapterId, question) =>
  request(`/ai/chapters/${chapterId}/ask`, { method: 'POST', token, body: { question }, timeout: 45000 });
export const getCharacters = (token, chapterId) => request(`/ai/chapters/${chapterId}/characters`, { token, timeout: 60000 });
export const explainTerm = (token, chapterId, term, context) =>
  request(`/ai/chapters/${chapterId}/explain`, { method: 'POST', token, body: { term, context }, timeout: 30000 });
// AI3: tìm truyện bằng mô tả
export const findStories = (token, query) => request('/ai/stories/find', { method: 'POST', token, body: { query }, timeout: 45000 });

export function recordChapterView(token, id) {
  return request(`/chapters/${id}/view`, { method: 'POST', token });
}

export const login = (username, password) =>
  request('/auth/login', { method: 'POST', body: { username, password } });

export const register = (account) => request('/auth/register', { method: 'POST', body: account });

export const forgotPassword = (email) =>
  request('/auth/password/forgot', { method: 'POST', body: { email } });

export const resetPassword = (email, code, newPassword) =>
  request('/auth/password/reset', { method: 'POST', body: { email, code, newPassword } });

export const getProfile = (token) => request('/profile', { token });
// Mới nhất trước; page bắt đầu từ 0. Có token thì bình luận bị ẩn của chính mình vẫn trả về (hidden: true).
export const getComments = (id, page = 0, size = 10, token) =>
  request(`/stories/${id}/comments?page=${page}&size=${size}`, { token });
// Banner đầu Trang chủ do admin chọn; mảng trống thì tự chọn truyện nổi bật
export const getBanners = () => request('/banners');
// extra: { parentId } để trả lời (GM15), { chapterId } để bình luận cuối chương (GM20)
export const postComment = (token, id, content, extra = {}) =>
  request(`/stories/${id}/comments`, { method: 'POST', token, body: { content, ...extra } });
export const deleteComment = (token, commentId) =>
  request(`/comments/${commentId}`, { method: 'DELETE', token });
export const getLibraryHistory = (token) => request('/profile/library', { token });
export const syncLibraryHistory = (token, changes) =>
  request('/profile/library', { method: 'PUT', token, body: changes });
export const clearLibraryVisits = (token) =>
  request('/profile/library/visits', { method: 'DELETE', token });
export const setFavorite = (token, id, enabled) =>
  request(`/profile/favorites/${id}?enabled=${enabled}`, { method: 'PUT', token });

export const getActivity = (token) => request('/profile/activity', { token });

// Thông báo chương mới (F11): máy nhận thông báo đẩy, và chương mới của truyện yêu thích từ mốc since (ms)
export const registerPushDevice = (token, pushToken) =>
  request('/profile/push-devices', { method: 'PUT', token, body: { token: pushToken } });
export const unregisterPushDevice = (token, pushToken) =>
  request('/profile/push-devices', { method: 'DELETE', token, body: { token: pushToken } });
export const getNewChapters = (token, since) =>
  request(`/profile/new-chapters?since=${Math.max(0, Math.floor(since || 0))}`, { token });

export const updateProfile = (token, profile) =>
  request('/profile', { method: 'PUT', body: profile, token });

export const changePassword = (token, currentPassword, newPassword) =>
  request('/profile/password', { method: 'PUT', body: { currentPassword, newPassword }, token });

export const getCategories = () => request('/categories');

// kind: 'avatar' hoặc 'cover'. image.uri là đường dẫn file ảnh trên máy.
// fetch của Expo không nhận kiểu { uri, name, type } cũ của React Native, phải gửi File của expo-file-system.
export function uploadProfileImage(token, kind, image) {
  const body = new FormData();
  body.append('image', new File(image.uri));
  return request(`/profile/${kind}`, { method: 'POST', body, token });
}

export const removeProfileImage = (token, kind) => request(`/profile/${kind}`, { method: 'DELETE', token });

// GM1: tự xóa tài khoản (cần mật khẩu)
export const deleteAccount = (token, password) =>
  request('/profile', { method: 'DELETE', token, body: { password } });

// GM2: đánh giá 1–5 sao. Không đăng nhập vẫn xem được điểm trung bình.
export const getRating = (token, id) => request(`/stories/${id}/rating`, { token });
export const rateStory = (token, id, score) =>
  request(`/stories/${id}/rating`, { method: 'PUT', token, body: { score } });
export const unrateStory = (token, id) => request(`/stories/${id}/rating`, { method: 'DELETE', token });

// GM3: metric views | favorites | rating; period day | week | month | all
export const getRankings = (metric, period) =>
  request(`/rankings?metric=${encodeURIComponent(metric)}&period=${encodeURIComponent(period)}`);

// GM4: type STORY | COMMENT
export const reportContent = (token, report) => request('/reports', { method: 'POST', token, body: report });

// GM11: hộp thư thông báo
export const getNotices = (token) => request('/profile/notices', { token });
export const getUnreadNotices = (token) => request('/profile/notices/unread', { token });
export const readNotices = (token) => request('/profile/notices/read', { method: 'PUT', token });

// GM8: đường dẫn https để chia sẻ truyện (trang công khai của backend, mở app nếu đã cài)
const SHARE_BASE = process.env.EXPO_PUBLIC_SHARE_URL || BASE_URL.replace(/\/api\/v1\/?$/, '');
export const storyShareUrl = (id) => `${SHARE_BASE}/s/${id}`;
export const readingListShareUrl = (code) => `${SHARE_BASE}/l/${code}`;

// GM23: gói tháng VIP (trả qua VNPay như nạp xu)
export const getVip = (token) => request('/wallet/vip', { token });
export const startVip = (token, appReturn) => request('/wallet/vip', { method: 'POST', token, body: { appReturn } });

// GM24: tặng xu cho truyện
export const getSupporters = (token, storyId) => request(`/stories/${storyId}/supporters`, { token });
export const donate = (token, storyId, coins, message) =>
  request(`/stories/${storyId}/donations`, { method: 'POST', token, body: { coins, message } });

// GM25: danh sách đọc tự tạo
export const getReadingLists = (token, storyId) => request('/reading-lists' + (storyId ? `?storyId=${storyId}` : ''), { token });
export const getReadingList = (token, id) => request(`/reading-lists/${id}`, { token });
export const getSharedReadingList = (token, code) => request(`/reading-lists/shared/${encodeURIComponent(code)}`, { token });
export const createReadingList = (token, list) => request('/reading-lists', { method: 'POST', token, body: list });
export const updateReadingList = (token, id, list) => request(`/reading-lists/${id}`, { method: 'PUT', token, body: list });
export const deleteReadingList = (token, id) => request(`/reading-lists/${id}`, { method: 'DELETE', token });
export const setInReadingList = (token, id, storyId, on) =>
  request(`/reading-lists/${id}/stories/${storyId}`, { method: on ? 'PUT' : 'DELETE', token });

// GM27: huy hiệu hiện cạnh tên
export const setFeaturedBadge = (token, key) => request('/profile/featured-badge', { method: 'PUT', token, body: { key: key || '' } });
