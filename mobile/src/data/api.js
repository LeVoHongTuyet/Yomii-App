import { PermissionsAndroid, Platform } from 'react-native';

// Máy ảo Android gọi máy tính qua 10.0.2.2 (không dùng localhost)
const BASE_URL =
  process.env.EXPO_PUBLIC_API_URL || 'http://10.0.2.2:8080/yomiiapp/api/v1';

// Android 17 trở lên phải xin quyền mới gọi được máy trong mạng nội bộ
let permission;
function askLocalNetwork() {
  if (Platform.OS !== 'android' || Platform.Version < 37) return;
  permission ??= PermissionsAndroid.request('android.permission.ACCESS_LOCAL_NETWORK');
  return permission;
}

async function request(path, { method = 'GET', body, token } = {}) {
  await askLocalNetwork();
  // Quá 15 giây không trả lời thì báo lỗi thay vì quay mãi
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 15000);
  const headers = {};
  if (body) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;
  let response;
  try {
    response = await fetch(BASE_URL + path, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });
  } catch {
    throw new Error('Không kết nối được server. Kiểm tra backend đã chạy chưa.');
  } finally {
    clearTimeout(timer);
  }

  const data = await response.json().catch(() => null);
  if (!response.ok) {
    const error = new Error(data?.message || 'Có lỗi xảy ra.');
    error.status = response.status;
    throw error;
  }
  return data;
}

// sort: 'new' (mới nhất) hoặc 'views' (xem nhiều). Giá trị trống thì không gửi.
export function getStories(filters = {}) {
  const query = Object.entries({ sort: 'new', page: 0, size: 10, ...filters })
    .filter(([, value]) => value !== '' && value !== undefined)
    .map(([key, value]) => `${key}=${encodeURIComponent(value)}`)
    .join('&');
  return request(`/stories?${query}`);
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

export const login = (username, password) =>
  request('/auth/login', { method: 'POST', body: { username, password } });

export const register = (account) => request('/auth/register', { method: 'POST', body: account });

export const getProfile = (token) => request('/profile', { token });

export const updateProfile = (token, profile) =>
  request('/profile', { method: 'PUT', body: profile, token });

export const changePassword = (token, currentPassword, newPassword) =>
  request('/profile/password', { method: 'PUT', body: { currentPassword, newPassword }, token });

export const getCategories = () => request('/categories');
