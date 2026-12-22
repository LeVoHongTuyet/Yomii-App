import Constants from 'expo-constants';
import * as Notifications from 'expo-notifications';
import { AndroidImportance } from 'expo-notifications';
import { router } from 'expo-router';
import * as SecureStore from 'expo-secure-store';
import { createContext, createElement, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { AppState, Platform } from 'react-native';
import { groupNewChapters, nextSince, NOTIFY_CHANNEL, routeForNotification } from '../services/newChapters';
import { PUSH_TOKEN_KEY, useAuth } from './useAuth';

// Thông báo chương mới (F11).
// Bản build có EAS projectId: máy đăng ký mã Expo với server, server tự gửi thông báo đẩy khi có chương mới.
// Expo Go (không có thông báo đẩy từ xa trên Android): khi app mở hoặc quay lại, hỏi server chương mới
// của truyện yêu thích rồi hiện thông báo ngay trên máy.
const ENABLED_KEY = 'yomii.notify';
const SINCE_KEY = 'yomii.notifySince';
const CHECK_EVERY_MS = 5 * 60 * 1000;

Notifications.setNotificationHandler({
  handleNotification: async () => ({
    shouldShowBanner: true,
    shouldShowList: true,
    shouldPlaySound: true,
    shouldSetBadge: false,
  }),
});

function projectId() {
  return Constants?.expoConfig?.extra?.eas?.projectId ?? Constants?.easConfig?.projectId ?? null;
}

// Mã Expo của máy, hoặc null khi bản build không nhận được thông báo đẩy (Expo Go, chưa có projectId)
async function expoPushToken() {
  const id = projectId();
  if (!id) return null;
  try {
    return (await Notifications.getExpoPushTokenAsync({ projectId: id })).data;
  } catch (e) {
    console.warn('Không lấy được mã thông báo đẩy', e?.message);
    return null;
  }
}

const Context = createContext({ enabled: false, enable: async () => 'off', disable: async () => {} });

export function ChapterNotificationsProvider({ children }) {
  const { user, getNewChapters, setPushDevice } = useAuth();
  const [enabled, setEnabled] = useState(() => SecureStore.getItem(ENABLED_KEY) === 'on');
  const checking = useRef(false);

  // Bấm thông báo thì mở trang truyện (kể cả khi app đang tắt và được mở bằng thông báo)
  useEffect(() => {
    const open = (response) => {
      const route = routeForNotification(response?.notification?.request?.content?.data);
      if (route) router.push(route);
    };
    Notifications.getLastNotificationResponseAsync().then((response) => {
      if (response) {
        open(response);
        Notifications.clearLastNotificationResponseAsync().catch(() => {});
      }
    });
    const sub = Notifications.addNotificationResponseReceivedListener(open);
    return () => sub.remove();
  }, []);

  // Có mã đẩy thì đăng ký lại cho tài khoản đang đăng nhập; đổi tài khoản thì mã chuyển theo
  useEffect(() => {
    const pushToken = SecureStore.getItem(PUSH_TOKEN_KEY);
    if (enabled && user && pushToken) setPushDevice(pushToken, true).catch(() => {});
  }, [enabled, user, setPushDevice]);

  const check = useCallback(async () => {
    if (!enabled || !user || checking.current || SecureStore.getItem(PUSH_TOKEN_KEY)) return;
    checking.current = true;
    try {
      const since = Number(SecureStore.getItem(SINCE_KEY)) || 0;
      if (!since) {
        // Lần đầu: chỉ báo chương đăng từ bây giờ
        await SecureStore.setItemAsync(SINCE_KEY, String(Date.now()));
        return;
      }
      const items = await getNewChapters(since);
      for (const group of groupNewChapters(items)) {
        await Notifications.scheduleNotificationAsync({
          content: {
            title: group.title,
            body: group.body,
            data: { storyId: group.storyId, chapterId: group.chapterId },
          },
          trigger: null,
        });
      }
      await SecureStore.setItemAsync(SINCE_KEY, String(nextSince(items, since)));
    } catch (e) {
      console.warn('Không kiểm tra được chương mới', e?.message);
    } finally {
      checking.current = false;
    }
  }, [enabled, user, getNewChapters]);

  useEffect(() => {
    check();
    const sub = AppState.addEventListener('change', (state) => state === 'active' && check());
    const timer = setInterval(() => AppState.currentState === 'active' && check(), CHECK_EVERY_MS);
    return () => {
      sub.remove();
      clearInterval(timer);
    };
  }, [check]);

  // Bật: xin quyền, rồi đăng ký mã đẩy nếu bản build hỗ trợ. Trả 'on' hoặc 'denied'.
  const enable = useCallback(async () => {
    if (Platform.OS === 'android') {
      // Kênh riêng cho Android 8+ (server gửi kèm channelId này). Expo Go có lúc từ chối tạo kênh:
      // khi đó thông báo đi vào kênh mặc định, vẫn hiện bình thường.
      await Notifications.setNotificationChannelAsync(NOTIFY_CHANNEL, {
        name: 'Chương mới',
        importance: AndroidImportance.HIGH,
        vibrationPattern: [0, 250, 250, 250],
        lightColor: '#7c16e0',
      }).catch((e) => console.warn('Không tạo được kênh thông báo', e?.message));
    }
    let permission = await Notifications.getPermissionsAsync();
    if (!permission.granted && permission.canAskAgain) permission = await Notifications.requestPermissionsAsync();
    if (!permission.granted) return 'denied';

    const pushToken = await expoPushToken();
    if (pushToken) {
      await setPushDevice(pushToken, true);
      await SecureStore.setItemAsync(PUSH_TOKEN_KEY, pushToken);
    }
    await SecureStore.setItemAsync(SINCE_KEY, String(Date.now()));
    await SecureStore.setItemAsync(ENABLED_KEY, 'on');
    setEnabled(true);
    return 'on';
  }, [setPushDevice]);

  const disable = useCallback(async () => {
    const pushToken = SecureStore.getItem(PUSH_TOKEN_KEY);
    if (pushToken) {
      await setPushDevice(pushToken, false).catch(() => {});
      await SecureStore.deleteItemAsync(PUSH_TOKEN_KEY);
    }
    await SecureStore.setItemAsync(ENABLED_KEY, 'off');
    setEnabled(false);
  }, [setPushDevice]);

  return createElement(Context.Provider, { value: { enabled, enable, disable } }, children);
}

export function useChapterNotifications() {
  return useContext(Context);
}
