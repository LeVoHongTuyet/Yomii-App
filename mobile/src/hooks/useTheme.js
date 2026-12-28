import AsyncStorage from '@react-native-async-storage/async-storage';
import { createContext, createElement, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useColorScheme as useSystemScheme } from 'react-native';

import { darkColor, themeStyles } from '../services/darkColors';

const KEY = 'yomii.theme';
const MODES = ['system', 'light', 'dark'];

const ThemeContext = createContext({ mode: 'system', dark: false, setMode: () => {} });

// Chế độ: 'system' theo máy, 'light' luôn sáng, 'dark' luôn tối. Lựa chọn được lưu lại trong máy.
export function ThemeProvider({ children }) {
  const system = useSystemScheme();
  const [mode, setModeState] = useState('system');

  useEffect(() => {
    AsyncStorage.getItem(KEY)
      .then((saved) => MODES.includes(saved) && setModeState(saved))
      .catch(() => {});
  }, []);

  const setMode = useCallback((next) => {
    setModeState(next);
    AsyncStorage.setItem(KEY, next).catch(() => {});
  }, []);

  const dark = mode === 'dark' || (mode === 'system' && system === 'dark');
  const value = useMemo(() => ({ mode, dark, setMode }), [mode, dark, setMode]);
  return createElement(ThemeContext.Provider, { value }, children);
}

// t.bg('#fff') / t.fg('#18131b'): đổi một màu viết sẵn cho giao diện sáng sang màu hợp với chế độ hiện tại
export function useTheme() {
  const { mode, dark, setMode } = useContext(ThemeContext);
  return useMemo(
    () => ({
      mode,
      dark,
      setMode,
      bg: (color) => (dark ? darkColor(color, 'bg') : color),
      fg: (color) => (dark ? darkColor(color, 'fg') : color),
      grad: (color) => (dark ? darkColor(color, 'grad') : color),
    }),
    [mode, dark, setMode],
  );
}

// Bọc kết quả StyleSheet.create: trong chế độ tối, mọi màu nền/viền/chữ được đổi tự động
export function useThemed(styles) {
  const { dark } = useContext(ThemeContext);
  return useMemo(() => (dark ? themeStyles(styles) : styles), [dark, styles]);
}
