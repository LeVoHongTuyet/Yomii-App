import Constants from 'expo-constants';
import { File } from 'expo-file-system';
import { PermissionsAndroid, Platform } from 'react-native';

import { parseResponse } from '../services/apiResponse';

// Máy ảo Android gọi máy tính qua 10.0.2.2 (không dùng localhost)
const ENV_URL = process.env.EXPO_PUBLIC_API_URL || 'http://10.0.2.2:8080/yomiiapp/api/v1';

// Lúc dev, backend chạy cùng máy với Expo. Lấy IP máy tính mà Expo đang dùng
// (iPhone/Android thật tải JS từ IP này) để khỏi phải sửa .env mỗi lần đổi Wi-Fi.
// Web thì gọi theo host đang mở trang (localhost...).
function devHost() {
  if (Platform.OS === 'web') return globalThis.location?.hostname || 'localhost';
  if (!__DEV__) return null;
  const host = Constants.expoConfig?.hostUri?.split(':')[0];
  // Chế độ tunnel (*.exp.direct) không trỏ về máy tính nên bỏ qua, dùng .env
  if (!host || host.endsWith('.exp.direct')) return null;
  return host;
}

function apiUrl() {
  const host = devHost();
  if (!host) return ENV_URL;
  const url = new URL(ENV_URL);
  url.hostname = host;
  return url.toString().replace(/\/$/, '');
}

const BASE_URL = apiUrl();

// Android 17 trở lên phải xin quyền mới gọi được máy trong mạng nội bộ
let permission;
function askLocalNetwork() {
  if (Platform.OS !== 'android' || Platform.Version < 37) return;
  if (/^https?:\/\/(localhost|127\.0\.0\.1)(:|\/|$)/i.test(BASE_URL)) return;
  permission ??= PermissionsAndroid.request('android.permission.ACCESS_LOCAL_NETWORK');
  return permission;
}

async function request(path, { method = 'GET', body, token } = {}) {
  await askLocalNetwork();
  // Quá 15 giây không trả lời thì báo lỗi thay vì quay mãi
  const controller = new AbortController();
  // Tải ảnh lên chậm hơn nên chờ lâu hơn
  const form = typeof FormData !== 'undefined' && body instanceof FormData;
  const timer = setTimeout(() => controller.abort(), form ? 60000 : 15000);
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
  if (filters.sort === 'updated') {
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

export function getChapters(storyId) {
  return request(`/stories/${storyId}/chapters`);
}

export function getChapter(id) {
  return request(`/chapters/${id}`);
}

export function recordChapterView(token, id) {
  return request(`/chapters/${id}/view`, { method: 'POST', token });
}

export const login = (username, password) =>
  request('/auth/login', { method: 'POST', body: { username, password } });

export const register = (account) => request('/auth/register', { method: 'POST', body: account });

// Quên mật khẩu: gửi mã về email -> đổi mã lấy resetToken -> đặt mật khẩu mới
export const requestPasswordReset = (email) =>
  request('/auth/password-reset', { method: 'POST', body: { email } });
export const verifyPasswordReset = (email, code) =>
  request('/auth/password-reset/verify', { method: 'POST', body: { email, code } });
export const confirmPasswordReset = (resetToken, password) =>
  request('/auth/password-reset/confirm', { method: 'POST', body: { resetToken, password } });

export const getProfile = (token) => request('/profile', { token });
// sort: 'all' (theo thứ tự đăng), 'top' (nhiều lượt thích), 'new' (mới nhất); page bắt đầu từ 0.
// Gửi kèm token (nếu có) để server biết bình luận nào của mình, mình đã thích bình luận nào.
export const getComments = (id, { sort = 'all', page = 0, size = 10, token } = {}) =>
  request(`/stories/${id}/comments?sort=${sort}&page=${page}&size=${size}`, { token });
export const getReplies = (commentId, token) => request(`/comments/${commentId}/replies`, { token });
export const postComment = (token, id, content, parentId) =>
  request(`/stories/${id}/comments`, { method: 'POST', token, body: { content, parentId: parentId ?? null } });
export const deleteComment = (token, commentId) =>
  request(`/comments/${commentId}`, { method: 'DELETE', token });
export const likeComment = (token, commentId, enabled) =>
  request(`/comments/${commentId}/like?enabled=${enabled}`, { method: 'PUT', token });
export const reportComment = (token, commentId, reason) =>
  request(`/comments/${commentId}/report`, { method: 'POST', token, body: { reason } });
export const getLibraryHistory = (token) => request('/profile/library', { token });
export const syncLibraryHistory = (token, changes) =>
  request('/profile/library', { method: 'PUT', token, body: changes });
export const clearLibraryVisits = (token) =>
  request('/profile/library/visits', { method: 'DELETE', token });
export const setFavorite = (token, id, enabled) =>
  request(`/profile/favorites/${id}?enabled=${enabled}`, { method: 'PUT', token });

export const getActivity = (token) => request('/profile/activity', { token });

export const updateProfile = (token, profile) =>
  request('/profile', { method: 'PUT', body: profile, token });

// Điểm danh hôm nay, server cộng xu và trả hồ sơ mới
export const checkIn = (token) => request('/profile/check-in', { method: 'POST', token });

export const changePassword = (token, currentPassword, newPassword) =>
  request('/profile/password', { method: 'PUT', body: { currentPassword, newPassword }, token });

export const getCategories = () => request('/categories');

// Ví xu và thông báo
export const getCoinPackages = () => request('/coin-packages');
export const topUp = (token, packageId, method) =>
  request('/profile/coins/top-up', { method: 'POST', token, body: { packageId, method } });
export const getNotifications = (token) => request('/profile/notifications', { token });
export const getUnreadNotifications = (token) => request('/profile/notifications/unread', { token });
export const markNotificationsRead = (token) =>
  request('/profile/notifications/read', { method: 'POST', token });

// kind: 'avatar' hoặc 'cover'. image.uri là đường dẫn file ảnh trên máy.
// fetch của Expo không nhận kiểu { uri, name, type } cũ của React Native, phải gửi File của expo-file-system.
// Trên web, image.uri là blob:/data: URL nên đọc thành Blob rồi gửi như file bình thường.
export async function uploadProfileImage(token, kind, image) {
  const body = new FormData();
  if (Platform.OS === 'web') {
    const blob = await (await fetch(image.uri)).blob();
    body.append('image', blob, image.fileName || `${kind}.jpg`);
  } else {
    body.append('image', new File(image.uri));
  }
  return request(`/profile/${kind}`, { method: 'POST', body, token });
}

export const removeProfileImage = (token, kind) => request(`/profile/${kind}`, { method: 'DELETE', token });
