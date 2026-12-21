package com.yomii_app.backend.api;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

// Giới hạn theo tài khoản và truyện cho một tiến trình backend.
final class StoryViewWindow {
    private static final long WINDOW_NANOS = Duration.ofMinutes(30).toNanos();
    private static final int MAX_ENTRIES = 50_000;
    private final Map<Key, Long> recentViews = new LinkedHashMap<>();

    record Key(String readerId, Long storyId) {}

    synchronized Long reserve(Key key) {
        long now = System.nanoTime();
        var entries = recentViews.values().iterator();
        while (entries.hasNext() && now - entries.next() >= WINDOW_NANOS) {
            entries.remove();
        }
        if (recentViews.containsKey(key) || recentViews.size() >= MAX_ENTRIES) return null;
        recentViews.put(key, now);
        return now;
    }

    synchronized void release(Key key, long reservedAt) {
        recentViews.remove(key, reservedAt);
    }
}
