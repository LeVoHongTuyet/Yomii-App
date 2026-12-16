import { useCallback, useEffect, useRef, useState } from 'react';

import { getStories } from '../data/api';

// Tải danh sách truyện, kéo xuống cuối thì tải thêm trang sau
export function useStories(filters) {
  // Đổi bộ lọc thì tải lại từ trang đầu
  const key = JSON.stringify(filters);
  const [stories, setStories] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const page = useRef(0);
  const totalPages = useRef(1);
  const latest = useRef(0);
  const busy = useRef(false);

  const load = useCallback(
    async (nextPage) => {
      const request = ++latest.current;
      busy.current = true;
      setLoading(true);
      setError('');
      try {
        const data = await getStories({ ...JSON.parse(key), page: nextPage });
        if (request !== latest.current) return; // đã đổi bộ lọc, bỏ kết quả cũ
        page.current = data.page;
        totalPages.current = data.totalPages;
        setStories((old) => (nextPage === 0 ? data.items : [...old, ...data.items]));
      } catch (e) {
        if (request === latest.current) setError(e.message);
      } finally {
        if (request === latest.current) {
          busy.current = false;
          setLoading(false);
        }
      }
    },
    [key]
  );

  useEffect(() => {
    setStories([]);
    load(0);
  }, [load]);

  const refresh = () => load(0);

  const loadMore = () => {
    if (!busy.current && page.current + 1 < totalPages.current) {
      load(page.current + 1);
    }
  };

  return { stories, loading, error, refresh, loadMore };
}
