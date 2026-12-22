import * as SecureStore from 'expo-secure-store';
import { createContext, createElement, useContext, useEffect, useMemo, useState } from 'react';
import { Appearance } from 'react-native';
import { darkColor, isDarkChoice, normalizeChoice, splitColorClasses } from '../services/palette';

const KEY = 'yomii.theme';
// Giao diện hiện tại cho các hàm c() và themed(): đặt trước khi cây màn hình được dựng lại.
const current = { dark: false, version: 0 };

function applyDark(dark) {
  if (current.dark !== dark) {
    current.dark = dark;
    current.version++;
  }
}

function readChoice() {
  try {
    return normalizeChoice(SecureStore.getItem(KEY));
  } catch {
    return 'system';
  }
}

// Màu thiết kế cho nền sáng → màu đang dùng (đổi sang màu tối khi bật chế độ tối)
export function c(color) {
  return current.dark ? darkColor(color) : color;
}

// className NativeWind theo giao diện: <Text {...tw('text-gray-700')} />. Ở chế độ tối các lớp màu
// được đổi thành style (Tailwind chỉ sinh sẵn các lớp màu sáng).
export function tw(classes, style) {
  if (!current.dark) return { className: classes, style };
  const split = splitColorClasses(classes, darkColor);
  return { className: split.className, style: style ? [split.style, style] : split.style };
}

export function isDark() {
  return current.dark;
}

// Style/bảng màu khai báo ở đầu file: tính lại theo giao diện hiện tại, lưu sẵn cho mỗi giao diện.
export function themed(build) {
  const cache = {};
  const value = () => (cache[current.dark] ??= build());
  return new Proxy({}, {
    get: (_, key) => value()[key],
    has: (_, key) => key in value(),
    ownKeys: () => Reflect.ownKeys(value()),
    getOwnPropertyDescriptor: (_, key) => ({ ...Reflect.getOwnPropertyDescriptor(value(), key), configurable: true }),
  });
}

const ThemeContext = createContext({ choice: 'system', dark: false, setChoice: () => {} });

export function ThemeProvider({ children }) {
  const [choice, setChoiceState] = useState(readChoice);
  const [system, setSystem] = useState(() => Appearance.getColorScheme());

  useEffect(() => {
    const sub = Appearance.addChangeListener(({ colorScheme }) => {
      // Khi app tự ép sáng/tối thì Appearance báo lại chính giá trị đó; chỉ nghe máy khi chọn "Theo máy"
      if (readChoice() === 'system') setSystem(colorScheme);
    });
    return () => sub.remove();
  }, []);

  const dark = isDarkChoice(choice, system);
  applyDark(dark);

  useEffect(() => {
    // Chữ, ô nhập và thanh hệ thống mặc định của Android đi theo lựa chọn này
    Appearance.setColorScheme(choice === 'system' ? 'unspecified' : choice);
  }, [choice]);

  const value = useMemo(() => ({
    choice,
    dark,
    setChoice(next) {
      const picked = normalizeChoice(next);
      SecureStore.setItem(KEY, picked);
      if (picked === 'system') {
        Appearance.setColorScheme('unspecified');
        setSystem(Appearance.getColorScheme());
      }
      setChoiceState(picked);
      // true khi giao diện thật sự đổi (cây màn hình sẽ được dựng lại)
      return isDarkChoice(picked, picked === 'system' ? Appearance.getColorScheme() : system) !== dark;
    },
  }), [choice, dark, system]);

  return createElement(ThemeContext.Provider, { value }, children);
}

export function useTheme() {
  return useContext(ThemeContext);
}
