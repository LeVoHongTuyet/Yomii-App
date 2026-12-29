import * as SecureStore from 'expo-secure-store';
import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { AppState } from 'react-native';

import * as api from '../data/api';
import { checkSession, parseProfile } from '../services/session';

const TOKEN_KEY = 'yomii_token';
// Mã thông báo đẩy của máy đã gửi lên server (F11), dùng chung với useChapterNotifications
export const PUSH_TOKEN_KEY = 'yomii.pushToken';
const PROFILE_KEY = 'yomii_profile';
const RETRY_MS = 15000;
const AuthContext = createContext(null);
const needLogin = () => Promise.reject(Object.assign(new Error('Vui lòng đăng nhập.'), { status: 401 }));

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
  // Gán ngay khi render để các màn đọc chương gọi API kèm token (TT3)
  api.setReaderToken(token);
  const getActivity = useCallback(() => (token ? api.getActivity(token) : Promise.resolve(null)), [token]);
  // Ví xu (TT1–TT4); chưa đăng nhập thì báo lỗi để màn hình mời đăng nhập
  const getWallet = useCallback(() => (token ? api.getWallet(token) : needLogin()), [token]);
  const startTopup = useCallback((packId, appReturn) => (token ? api.startTopup(token, packId, appReturn) : needLogin()), [token]);
  const getTopup = useCallback((txnRef) => (token ? api.getTopup(token, txnRef) : needLogin()), [token]);
  const getTransactions = useCallback((type) => (token ? api.getTransactions(token, type) : needLogin()), [token]);
  const unlockChapter = useCallback((id) => (token ? api.unlockChapter(token, id) : needLogin()), [token]);
  const getCheckIn = useCallback(() => (token ? api.getCheckIn(token) : needLogin()), [token]);
  const checkIn = useCallback(() => (token ? api.checkIn(token) : needLogin()), [token]);
  // Gọi một hàm api cần đăng nhập: authed(api.getMissions), authed(api.claimMission, 'READ')
  const authed = useCallback((fn, ...args) => (token ? fn(token, ...args) : needLogin()), [token]);
  // Hàm api không bắt buộc đăng nhập nhưng có token thì gửi kèm
  const optional = useCallback((fn, ...args) => fn(token, ...args), [token]);
  const getNewChapters = useCallback((since) => (
    token ? api.getNewChapters(token, since) : Promise.resolve([])
  ), [token]);
  const setPushDevice = useCallback((pushToken, enabled) => {
    if (!token) return Promise.resolve();
    return enabled ? api.registerPushDevice(token, pushToken) : api.unregisterPushDevice(token, pushToken);
  }, [token]);
  // Các API dưới đây dùng token khi có; chưa đăng nhập vẫn gọi được phần công khai
  const getRating = useCallback((id) => api.getRating(token, id), [token]);
  const getComments = useCallback((id, page, size) => api.getComments(id, page, size, token), [token]);
  const getUnreadNotices = useCallback(() => (token ? api.getUnreadNotices(token) : Promise.resolve(0)), [token]);
  const getNotices = useCallback(() => (token ? api.getNotices(token) : Promise.resolve({ unread: 0, items: [] })), [token]);
  const recordChapterView = useCallback((id) => (
    token ? api.recordChapterView(token, id) : Promise.resolve()
  ), [token]);
  const exchangeLibrary = useCallback((changes) => {
    if (!token) return Promise.resolve(null);
    return changes ? api.syncLibraryHistory(token, changes) : api.getLibraryHistory(token);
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
    // Máy này thôi nhận thông báo chương mới của tài khoản vừa đăng xuất (F11)
    const [oldToken, pushToken] = await Promise.all([
      SecureStore.getItemAsync(TOKEN_KEY),
      SecureStore.getItemAsync(PUSH_TOKEN_KEY),
    ]);
    if (oldToken && pushToken) api.unregisterPushDevice(oldToken, pushToken).catch(() => {});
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

  function rateStory(id, score, review) {
    return withToken((t) => (score ? api.rateStory(t, id, score, review) : api.unrateStory(t, id)));
  }

  function reportContent(report) {
    return withToken((t) => api.reportContent(t, report));
  }

  function readNotices() {
    return withToken((t) => api.readNotices(t));
  }

  // GM1: xóa tài khoản xong thì đăng xuất trên máy
  async function deleteAccount(password) {
    await withToken((t) => api.deleteAccount(t, password));
    await logout();
  }

  function postComment(id, content, extra) {
    return withToken((t) => api.postComment(t, id, content, extra));
  }

  function deleteComment(commentId) {
    return withToken((t) => api.deleteComment(t, commentId));
  }

  async function login(username, password) {
    await save(await api.login(username, password));
  }

  async function loginWithGoogle(idToken) {
    await save(await api.googleLogin(idToken));
  }

  // Chỉ tạo tài khoản, người dùng tự đăng nhập lại sau đó
  async function register(account) {
    await api.register(account);
  }

  // Xác minh email xong thì cập nhật hồ sơ lưu trên máy
  async function markEmailVerified() {
    if (user) await saveProfile({ ...user, emailVerified: true });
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

  // Quên mật khẩu: nhập đúng mã thì server trả token mới, đăng nhập luôn
  async function resetPassword(email, code, newPassword) {
    await save(await api.resetPassword(email, code, newPassword));
  }

  async function changePassword(currentPassword, newPassword) {
    await save(await withToken((t) => api.changePassword(t, currentPassword, newPassword)));
  }

  return (
    <AuthContext.Provider
      value={{ user, ready, sessionError, retrySession, login, loginWithGoogle, register, logout, updateProfile, markEmailVerified, setProfileImage, changePassword, resetPassword, getActivity,
        setFavorite, recordChapterView, postComment, deleteComment, exchangeLibrary, clearServerVisits, getNewChapters, setPushDevice,
        getRating, getComments, rateStory, getWallet, startTopup, getTopup, getTransactions, unlockChapter, getCheckIn, checkIn, authed, optional, reportContent, getNotices, getUnreadNotices, readNotices, deleteAccount }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
