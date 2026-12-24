import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { useAuth } from './useAuth';

// Số tin chưa đọc trong hộp thư (GM11), tải lại mỗi lần quay về màn hình
export function useUnreadNotices() {
  const { user, getUnreadNotices } = useAuth();
  const [unread, setUnread] = useState(0);
  useFocusEffect(useCallback(() => {
    let live = true;
    if (!user) {
      setUnread(0);
      return undefined;
    }
    getUnreadNotices().then(n => { if (live) setUnread(Number(n) || 0); }).catch(() => {});
    return () => { live = false; };
  }, [user, getUnreadNotices]));
  return unread;
}
