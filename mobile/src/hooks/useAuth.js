import * as SecureStore from 'expo-secure-store';
import { createContext, useContext, useEffect, useState } from 'react';

import * as api from '../data/api';

const TOKEN_KEY = 'yomii_token';
const AuthContext = createContext(null);

// Giữ trạng thái đăng nhập cho cả app, token lưu trong SecureStore
export function AuthProvider({ children }) {
  const [token, setToken] = useState(null);
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    async function restore() {
      const saved = await SecureStore.getItemAsync(TOKEN_KEY);
      if (!saved) return;
      try {
        setUser(await api.getProfile(saved));
        setToken(saved);
      } catch (e) {
        // Token hết hạn thì bỏ. Mất mạng thì giữ lại cho lần mở sau.
        if (e.status === 401) await SecureStore.deleteItemAsync(TOKEN_KEY);
      }
    }
    restore().finally(() => setReady(true));
  }, []);

  async function save(session) {
    await SecureStore.setItemAsync(TOKEN_KEY, session.token);
    setToken(session.token);
    setUser(session.user);
  }

  async function logout() {
    await SecureStore.deleteItemAsync(TOKEN_KEY);
    setToken(null);
    setUser(null);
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

  async function login(username, password) {
    await save(await api.login(username, password));
  }

  async function register(account) {
    await api.register(account);
    await login(account.username, account.password);
  }

  async function updateProfile(profile) {
    setUser(await withToken((t) => api.updateProfile(t, profile)));
  }

  async function changePassword(currentPassword, newPassword) {
    await save(await withToken((t) => api.changePassword(t, currentPassword, newPassword)));
  }

  return (
    <AuthContext.Provider value={{ user, ready, login, register, logout, updateProfile, changePassword }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
