import { useCallback, useEffect, useRef, useState } from 'react';

import { getStories } from '../data/api';
import { mergeStoryPages } from '../services/storyPages';

const initial = { stories: [], loading: true, error: '' };

// Tải danh sách truyện, kéo xuống cuối thì tải thêm trang sau
export function useStories(filters, { keepPreviousData = false } = {}) {
  // Đổi bộ lọc thì tải lại từ trang đầu
  const key = JSON.stringify(filters);
  const [result, setResult] = useState(null);
  const cursor = useRef(null);
  const latest = useRef(0);
  const busy = useRef(false);

  const load = useCallback(
    async (nextPage) => {
      const request = ++latest.current;
      busy.current = true;
      setResult((prev) => {
        const previous = prev && (prev.key === key || keepPreviousData) ? prev : initial;
        return { ...previous, key, loading: true, error: '' };
      });
      try {
        const filters = JSON.parse(key);
        let replace = nextPage === 0;
        let snapshot = replace ? 'new' : cursor.current.snapshot;
        let data;
        while (request === latest.current) {
          try {
            data = await getStories({ ...filters, page: nextPage, snapshot });
          } catch (e) {
            if (e.status !== 409 || replace || request !== latest.current) throw e;
            // Snapshot hết hạn hoặc backend đã khởi động lại.
            nextPage = 0;
            replace = true;
            snapshot = 'new';
            continue;
          }
          if (request !== latest.current) return;
          if (data.items.length || data.page + 1 >= data.totalPages) break;
          // Có thể cả đoạn đã ẩn/xóa kể từ khi lấy thứ tự ban đầu.
          nextPage = data.page + 1;
          snapshot = data.snapshot;
        }
        if (request !== latest.current) return;
        cursor.current = { key, page: data.page, totalPages: data.totalPages, snapshot: data.snapshot };
        setResult((prev) => ({
          key, displayedFilters: filters, loading: false, error: '',
          stories: mergeStoryPages(replace || prev?.key !== key ? [] : prev.stories, data.items),
        }));
      } catch (e) {
        if (request === latest.current) {
          setResult((prev) => ({ ...prev, key, loading: false, error: e.message }));
        }
      } finally {
        if (request === latest.current) {
          busy.current = false;
        }
      }
    },
    [keepPreviousData, key]
  );

  const invalidateRequests = useCallback(() => {
    latest.current++;
    cursor.current = null;
    busy.current = false;
  }, []);

  useEffect(() => {
    let active = true;
    Promise.resolve().then(() => { if (active) load(0); });
    return () => {
      active = false;
      invalidateRequests();
    };
  }, [load, invalidateRequests]);

  const refresh = () => load(0);

  const loadMore = () => {
    const position = cursor.current;
    if (!busy.current && position?.key === key && position.page + 1 < position.totalPages) {
      return load(position.page + 1);
    }
  };

  const state = result?.key === key ? result
    : keepPreviousData && result ? { ...result, loading: true, error: '' } : initial;
  return { ...state, refresh, loadMore };
}
