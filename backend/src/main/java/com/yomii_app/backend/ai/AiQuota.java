package com.yomii_app.backend.ai;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Giới hạn số lần gọi AI của mỗi người trong 1 giờ (kết quả đã lưu không tính), tránh tốn quota miễn phí.
@Component
public class AiQuota {
    public static final int READER_PER_HOUR = 30;
    public static final int ADMIN_PER_HOUR = 60;

    private final Map<String, Deque<Instant>> calls = new ConcurrentHashMap<>();

    public void take(String who, int perHour) {
        Instant now = Instant.now();
        Deque<Instant> recent = calls.computeIfAbsent(who, k -> new ArrayDeque<>());
        synchronized (recent) {
            while (!recent.isEmpty() && recent.peekFirst().isBefore(now.minusSeconds(3600))) recent.pollFirst();
            if (recent.size() >= perHour) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Bạn dùng AI hơi nhiều, thử lại sau ít phút nhé.");
            }
            recent.addLast(now);
        }
    }
}
