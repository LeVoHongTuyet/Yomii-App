const limit = 20;

export function libraryChanges(history, visits, server) {
  const knownHistory = new Map(server.history.map(entry => [entry.storyId, entry]));
  const knownVisits = new Map(server.visits.map(entry => [entry.storyId, entry.viewedAt]));
  return {
    // Lịch sử cũ chưa có mốc thời gian. Nhập từ cũ đến mới để giữ thứ tự ban đầu.
    history: [...history].reverse().filter(entry => {
      const other = knownHistory.get(entry.storyId);
      if (!other) return true;
      const newer = (entry.readAt ?? 0) > (other.readAt ?? 0);
      return newer || (entry.id === other.id && (entry.percent ?? 0) > other.percent);
    }).map(({ id, percent, readAt }) => ({ id, percent: percent ?? 0, readAt: readAt ?? 0 })),
    visits: visits.filter(entry =>
      entry.viewedAt > Math.max(server.visitsClearedAt ?? 0, knownVisits.get(entry.storyId) ?? 0))
      .map(({ storyId, viewedAt }) => ({ storyId, viewedAt })),
  };
}

// Hai bản lịch sử giống nhau thì các màn hình không cần tải lại
export function sameHistory(a, b) {
  const fields = ['storyId', 'id', 'number', 'type', 'percent', 'readAt'];
  return a.length === b.length && a.every((row, i) => fields.every(field => row[field] === b[i][field]));
}

export function mergeReadingHistory(local, remote) {
  const byStory = new Map(remote.map(entry => [entry.storyId, entry]));
  for (const entry of local) {
    const other = byStory.get(entry.storyId);
    if (!other) {
      byStory.set(entry.storyId, entry);
    } else if (entry.id === other.id) {
      byStory.set(entry.storyId, {
        ...other,
        percent: Math.max(entry.percent ?? 0, other.percent ?? 0),
        readAt: Math.max(entry.readAt ?? 0, other.readAt ?? 0),
      });
    } else if ((entry.readAt ?? 0) > (other.readAt ?? 0)) {
      byStory.set(entry.storyId, entry);
    }
  }
  return [...byStory.values()].sort((a, b) => (b.readAt ?? 0) - (a.readAt ?? 0)).slice(0, limit);
}

export function mergeLibraryVisits(local, remote, clearedAt) {
  const byStory = new Map();
  for (const entry of [...local, ...remote]) {
    if (entry.viewedAt <= clearedAt) continue;
    const other = byStory.get(entry.storyId);
    if (!other || entry.viewedAt > other.viewedAt) {
      byStory.set(entry.storyId, { ...entry, genre: entry.genre ?? other?.genre });
    }
  }
  return [...byStory.values()].sort((a, b) => b.viewedAt - a.viewedAt).slice(0, limit);
}
