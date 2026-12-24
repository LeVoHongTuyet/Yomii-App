import { Directory, File, Paths } from 'expo-file-system';
import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { getChapter } from '../data/api';
import { addChapter, emptyIndex, imageExtension, isDownloaded, removeStory } from '../services/downloads';

// GM6: lưu chương vào bộ nhớ của app để đọc khi không có mạng.
// downloads/index.json: chỉ mục; downloads/c<id>.json: nội dung chương; downloads/p<id>/: ảnh truyện tranh.
const root = () => new Directory(Paths.document, 'downloads');
function ensureRoot() {
  const dir = root();
  if (!dir.exists) dir.create({ idempotent: true, intermediates: true });
  return dir;
}
const chapterFile = id => new File(root(), `c${id}.json`);
const pageDir = id => new Directory(root(), `p${id}`);

let queue = Promise.resolve();
// Ghi chỉ mục lần lượt để hai lần tải cùng lúc không ghi đè lên nhau
function withIndex(change) {
  const run = queue.catch(() => {}).then(async () => {
    const next = change(await readIndex());
    const file = new File(ensureRoot(), 'index.json');
    if (!file.exists) file.create();
    await file.write(JSON.stringify(next));
    return next;
  });
  queue = run;
  return run;
}

export async function readIndex() {
  try {
    const file = new File(root(), 'index.json');
    return file.exists ? JSON.parse(await file.text()) : emptyIndex();
  } catch {
    return emptyIndex();
  }
}

// Nội dung chương đã tải, hoặc null
export async function loadOfflineChapter(id) {
  try {
    const file = chapterFile(id);
    return file.exists ? JSON.parse(await file.text()) : null;
  } catch {
    return null;
  }
}

async function saveChapter(story, chapterId) {
  const chapter = await getChapter(chapterId);
  // Chương đọc sớm chưa mở khóa không có nội dung để lưu (TT3)
  if (chapter.locked) return;
  ensureRoot();
  let bytes = 0;
  let pages = chapter.pages;
  if (pages?.length) {
    const dir = pageDir(chapter.id);
    dir.create({ idempotent: true, intermediates: true });
    pages = [];
    for (const page of chapter.pages) {
      if (!page.imageUrl) {
        pages.push(page);
        continue;
      }
      const target = new File(dir, `${page.number}.${imageExtension(page.imageUrl)}`);
      const saved = await File.downloadFileAsync(page.imageUrl, target, { idempotent: true });
      bytes += saved.size || 0;
      pages.push({ ...page, imageUrl: saved.uri });
    }
  }
  const file = chapterFile(chapter.id);
  if (!file.exists) file.create();
  await file.write(JSON.stringify({ ...chapter, pages, offline: true }));
  bytes += file.size || 0;
  await withIndex(index => addChapter(index, story, chapter, bytes));
}

// Tải các chương chưa có; onProgress(đã xong, tổng). Lỗi giữa chừng thì giữ các chương đã tải.
export async function downloadChapters(story, chapterIds, onProgress) {
  const index = await readIndex();
  const todo = chapterIds.filter(id => !isDownloaded(index, story.id, id));
  for (let i = 0; i < todo.length; i++) {
    onProgress?.(i, todo.length);
    await saveChapter(story, todo[i]);
  }
  onProgress?.(todo.length, todo.length);
  return todo.length;
}

export async function deleteStoryDownloads(storyId) {
  const index = await readIndex();
  for (const id of Object.keys(index.stories?.[storyId]?.chapters || {})) {
    for (const item of [chapterFile(id), pageDir(id)]) {
      try {
        if (item.exists) item.delete();
      } catch (e) {
        console.warn('Không xóa được tệp tải về', e);
      }
    }
  }
  await withIndex(current => removeStory(current, storyId));
}

// Chỉ mục, tải lại mỗi lần quay về màn hình
export function useDownloadIndex() {
  const [index, setIndex] = useState(null);
  const reload = useCallback(() => {
    let live = true;
    readIndex().then(next => { if (live) setIndex(next); });
    return () => { live = false; };
  }, []);
  useFocusEffect(reload);
  return [index, reload];
}
