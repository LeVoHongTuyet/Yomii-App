import { File } from 'expo-file-system';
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

export const forgotPassword = (email) =>
  request('/auth/password/forgot', { method: 'POST', body: { email } });

export const resetPassword = (email, code, newPassword) =>
  request('/auth/password/reset', { method: 'POST', body: { email, code, newPassword } });

export const getProfile = (token) => request('/profile', { token });
// Mới nhất trước; page bắt đầu từ 0.
export const getComments = (id, page = 0, size = 10) =>
  request(`/stories/${id}/comments?page=${page}&size=${size}`);
export const postComment = (token, id, content) =>
  request(`/stories/${id}/comments`, { method: 'POST', token, body: { content } });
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
