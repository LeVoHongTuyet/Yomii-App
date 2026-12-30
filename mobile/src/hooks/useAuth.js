import * as SecureStore from '../services/storage';
import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { AppState } from 'react-native';

import * as api from '../data/api';
import { checkSession, parseProfile } from '../services/session';

const TOKEN_KEY = 'yomii_token';
const PROFILE_KEY = 'yomii_profile';
const RETRY_MS = 15000;
const AuthContext = createContext(null);

// Giữ trạng thái đăng nhập cho cả app, token lưu trong SecureStore
export function AuthProvider({ children }) {
  const [token, setToken] = useState(null);
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(false);
  // Token đọc từ máy, chưa được server xác nhận
  const [unverified, setUnverified] = useState(null);
  const [sessionError, setSessionError] = useState('');
  const version = useRef(0); // tăng mỗi khi phiên hoặc hồ sơ đổi, để bỏ kết quả kiểm tra cũ
  const checking = useRef(false);
  const restored = useRef(null); // hồ sơ đang hiện lấy từ máy; null thì phải cập nhật lại màn hình
  const getActivity = useCallback(() => (token ? api.getActivity(token) : Promise.resolve(null)), [token]);
  const recordChapterView = useCallback((id) => (
    token ? api.recordChapterView(token, id) : Promise.resolve()
  ), [token]);
  const exchangeLibrary = useCallback((changes) => {
    if (!token) return Promise.resolve(null);
    return changes ? api.syncLibraryHistory(token, changes) : api.getLibraryHistory(token);
  }, [token]);
  // Số thông báo chưa đọc (chấm đỏ trên chuông). Khách thì luôn 0.
  const [unreadCount, setUnread] = useState(0);
  const unread = token ? unreadCount : 0;
  const refreshUnread = useCallback(async () => {
    if (!token) return;
    try {
      setUnread((await api.getUnreadNotifications(token)).unread);
    } catch (e) {
      console.warn('đọc thông báo lỗi', e);
    }
  }, [token]);
  useEffect(() => {
    if (!token) return;
    api.getUnreadNotifications(token)
      .then((r) => setUnread(r.unread))
      .catch((e) => console.warn('đọc thông báo lỗi', e));
  }, [token]);
  const clearServerVisits = useCallback(() => (
    token ? api.clearLibraryVisits(token) : Promise.resolve(null)
  ), [token]);

  // Có hồ sơ lưu trên máy thì hiện tài khoản ngay, không chờ server
  useEffect(() => {
    async function restore() {
      const saved = await SecureStore.getItemAsync(TOKEN_KEY);
      if (!saved) return setReady(true);
      const profile = parseProfile(await SecureStore.getItemAsync(PROFILE_KEY));
      if (version.current) return; // vừa đăng nhập xong trong lúc đọc máy
      if (profile) {
        restored.current = JSON.stringify(profile);
        setUser(profile);
        setToken(saved);
        setReady(true);
      }
      setUnverified(saved);
    }
    restore().catch((e) => {
      console.warn(e);
      setReady(true);
    });
  }, []);

  const logout = useCallback(async () => {
    version.current++;
    await SecureStore.deleteItemAsync(TOKEN_KEY);
    await SecureStore.deleteItemAsync(PROFILE_KEY);
    setUnverified(null);
    setToken(null);
    setUser(null);
    setReady(true);
  }, []);

  const saveProfile = useCallback(async (profile) => {
    version.current++;
    setUser(profile);
    // Không ghi được bản lưu thì lần mở sau hỏi lại server
    await SecureStore.setItemAsync(PROFILE_KEY, JSON.stringify(profile)).catch(console.warn);
  }, []);

  const verify = useCallback(async () => {
    if (!unverified || checking.current) return;
    checking.current = true;
    const started = version.current;
    try {
      const result = await checkSession(api.getProfile, unverified);
      if (started !== version.current) return;
      if (result.status === 'unreachable') {
        restored.current = null;
        return setSessionError(result.error);
      }
      setSessionError('');
      if (result.status === 'expired') return await logout();
      setToken(unverified);
      // Hồ sơ không đổi thì giữ nguyên, tránh các màn tải lại lần nữa
      if (JSON.stringify(result.user) !== restored.current) await saveProfile(result.user);
      setUnverified(null);
      setReady(true);
    } finally {
      checking.current = false;
    }
  }, [unverified, logout, saveProfile]);

  // Mất kết nối thì giữ đăng nhập và thử lại định kỳ, hoặc khi quay lại app
  useEffect(() => {
    if (!unverified) return;
    const run = () => { verify().catch(console.warn); };
    run();
    const timer = setInterval(() => { if (AppState.currentState === 'active') run(); }, RETRY_MS);
    const subscription = AppState.addEventListener('change', (state) => { if (state === 'active') run(); });
    return () => {
      clearInterval(timer);
      subscription.remove();
    };
  }, [unverified, verify]);

  function retrySession() {
    setSessionError('');
    verify().catch(console.warn);
  }

  async function save(session) {
    version.current++;
    // Bỏ hồ sơ cũ trước để token mới không bao giờ đi với hồ sơ của người khác
    await SecureStore.deleteItemAsync(PROFILE_KEY);
    await SecureStore.setItemAsync(TOKEN_KEY, session.token);
    setUnverified(null);
    setToken(session.token);
    await saveProfile(session.user);
    setReady(true);
  }

  // Gọi API cần đăng nhập; server từ chối token thì đăng xuất
  async function withToken(call) {
    try {
      return await call(token);
    } catch (e) {
      if (e.status === 401) await logout();
      throw e;
    }
  }

  function setFavorite(id, enabled) {
    return withToken((t) => api.setFavorite(t, id, enabled));
  }

  // Đọc bình luận không cần đăng nhập; có token thì server đánh dấu thêm bình luận của mình, đã thích
  const getComments = useCallback((id, options) => api.getComments(id, { ...options, token }), [token]);
  const getReplies = useCallback((commentId) => api.getReplies(commentId, token), [token]);

  function postComment(id, content, parentId) {
    return withToken((t) => api.postComment(t, id, content, parentId));
  }

  function deleteComment(commentId) {
    return withToken((t) => api.deleteComment(t, commentId));
  }

  function likeComment(commentId, enabled) {
    return withToken((t) => api.likeComment(t, commentId, enabled));
  }

  function reportComment(commentId, reason) {
    return withToken((t) => api.reportComment(t, commentId, reason));
  }

  async function login(username, password) {
    await save(await api.login(username, password));
  }

  // Chỉ tạo tài khoản, người dùng tự đăng nhập lại sau đó
  async function register(account) {
    await api.register(account);
  }

  // Lấy lại hồ sơ (số xu, điểm danh) từ server; không đổi gì thì giữ nguyên để màn không vẽ lại
  async function refreshProfile() {
    const profile = await withToken((t) => api.getProfile(t));
    if (JSON.stringify(profile) !== JSON.stringify(user)) await saveProfile(profile);
  }

  async function checkIn() {
    await saveProfile(await withToken((t) => api.checkIn(t)));
  }

  // Thanh toán đang là giả lập: server cộng xu ngay, trả hồ sơ mới và phiếu giao dịch
  async function topUp(packageId, method) {
    const result = await withToken((t) => api.topUp(t, packageId, method));
    await saveProfile(result.profile);
    refreshUnread();
    return result.receipt;
  }

  async function getNotifications() {
    const result = await withToken((t) => api.getNotifications(t));
    setUnread(result.unread);
    return result.items;
  }

  async function markNotificationsRead() {
    setUnread(0);
    await withToken((t) => api.markNotificationsRead(t));
  }

  async function updateProfile(profile) {
    await saveProfile(await withToken((t) => api.updateProfile(t, profile)));
  }

  // kind: 'avatar' hoặc 'cover'; image null để gỡ ảnh
  async function setProfileImage(kind, image) {
    // Server từ chối token cũ ngay khi ảnh còn đang gửi, iPhone lại báo thành mất kết nối.
    // Nên kiểm tra đăng nhập bằng một request nhẹ trước khi gửi ảnh.
    try {
      await withToken((t) => api.getProfile(t));
    } catch (e) {
      if (e.status === 401) throw new Error('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.');
      throw e;
    }
    await saveProfile(
      await withToken((t) => (image ? api.uploadProfileImage(t, kind, image) : api.removeProfileImage(t, kind))),
    );
  }

  async function changePassword(currentPassword, newPassword) {
    await save(await withToken((t) => api.changePassword(t, currentPassword, newPassword)));
  }

  return (
    <AuthContext.Provider
      value={{ user, ready, sessionError, retrySession, login, register, logout, updateProfile, refreshProfile, checkIn, setProfileImage, changePassword, getActivity,
        setFavorite, recordChapterView, getComments, getReplies, postComment, deleteComment, likeComment, reportComment,
        exchangeLibrary, clearServerVisits, unread, refreshUnread, topUp, getNotifications, markNotificationsRead }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
