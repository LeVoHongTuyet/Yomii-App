import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { getLibraryBooks } from '../data/api';
import { buildShelves, viewedBooks } from '../services/library';
import { useAuth } from './useAuth';
import { clearVisits, loadHistory, syncLibrary, useHistoryKey } from './useHistory';

export function useLibrary() {
  const { getActivity, exchangeLibrary, clearServerVisits } = useAuth();
  const key = useHistoryKey();
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState(null);
  useFocusEffect(useCallback(() => {
    if (!key) return;
    let active = true;
    async function fetchBooks() {
      const [{ history, visits }, activity] = await Promise.all([
        syncLibrary(key, exchangeLibrary).catch(async () => ({
          history: await loadHistory(key),
          visits: await loadHistory(key + '.views'),
        })),
        getActivity().catch(error => ({ error: error.message })),
      ]);
      const favorites = activity?.favorites || [];
      const ids = [...new Set([...history, ...visits, ...favorites].map(item => item.storyId))];
      const books = await getLibraryBooks(ids);
      const [reading, liked, finished] = buildShelves(books, history, favorites);
      return { shelves: [reading, viewedBooks(books, visits, history), liked, finished], favoriteError: activity?.error };
    }
    fetchBooks().then(data => {
      if (active) setResult({ key, revision, ...data });
    }).catch(error => {
      if (active) setResult({ key, revision, error: error.message });
    });
    return () => { active = false; };
  }, [key, revision, getActivity, exchangeLibrary]));
  const current = result?.key === key ? result : null;
  return {
    ...current,
    loading: !current || current.revision !== revision,
    clearViewed: async () => {
      await clearVisits(key, clearServerVisits);
      setRevision(n => n + 1);
    },
    refresh: () => setRevision(n => n + 1),
  };
}
