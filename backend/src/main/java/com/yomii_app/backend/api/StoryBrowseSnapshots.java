package com.yomii_app.backend.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class StoryBrowseSnapshots {
    static final int MAX_IDS = 100_000;
    private static final int MAX_SESSIONS = 128;
    private static final long TTL_NANOS = Duration.ofMinutes(10).toNanos();
    private final Map<String, Saved> sessions = new LinkedHashMap<>();
    private int storedIds;

    private record Saved(Object filters, List<Long> ids, long createdAt) {}
    record Slice(String token, List<Long> ids, int total) {}

    synchronized String save(Object filters, List<Long> ids) {
        if (ids.size() > MAX_IDS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Danh sách quá lớn. Hãy thu hẹp bộ lọc.");
        }
        var oldest = sessions.values().iterator();
        long now = System.nanoTime();
        while (oldest.hasNext()) {
            Saved current = oldest.next();
            if (sessions.size() < MAX_SESSIONS && storedIds + ids.size() <= MAX_IDS
                    && now - current.createdAt() < TTL_NANOS) break;
            storedIds -= current.ids().size();
            oldest.remove();
        }
        String token = UUID.randomUUID().toString();
        sessions.put(token, new Saved(filters, List.copyOf(ids), now));
        storedIds += ids.size();
        return token;
    }

    synchronized Slice page(String token, Object filters, long offset, int size) {
        Saved saved = sessions.get(token);
        if (saved == null || !saved.filters().equals(filters)
                || System.nanoTime() - saved.createdAt() >= TTL_NANOS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Danh sách đã hết hạn. Vui lòng tải lại.");
        }
        int start = (int) Math.min(offset, saved.ids().size());
        return new Slice(token, saved.ids().subList(start, Math.min(start + size, saved.ids().size())), saved.ids().size());
    }
}
