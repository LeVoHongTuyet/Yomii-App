package com.yomii_app.backend.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

// C2: chặn dò mật khẩu. Sai 5 lần trong 15 phút thì tên đăng nhập đó bị chặn 15 phút,
// dùng chung cho app (API) và trang quản trị. Đăng nhập đúng thì xóa đếm.
@Component
public class LoginThrottle {
    public static final int MAX_FAILURES = 5;
    public static final Duration WINDOW = Duration.ofMinutes(15);
    public static final Duration BLOCK = Duration.ofMinutes(15);

    private record Entry(int failures, Instant first, Instant blockedUntil) {}

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private Clock clock = Clock.systemUTC();

    void setClock(Clock clock) {
        this.clock = clock;
    }

    private static String key(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }

    // Số phút còn bị chặn (làm tròn lên); 0 nếu được thử.
    public long blockedMinutes(String username) {
        Entry entry = entries.get(key(username));
        Instant now = clock.instant();
        if (entry == null || entry.blockedUntil() == null || !now.isBefore(entry.blockedUntil())) return 0;
        long seconds = Duration.between(now, entry.blockedUntil()).toSeconds();
        return Math.max(1, (seconds + 59) / 60);
    }

    public void failed(String username) {
        String key = key(username);
        if (key.isEmpty()) return;
        Instant now = clock.instant();
        entries.compute(key, (k, old) -> {
            if (old == null || now.isAfter(old.first().plus(WINDOW))
                    || (old.blockedUntil() != null && !now.isBefore(old.blockedUntil()))) {
                old = new Entry(0, now, null);
            }
            int failures = old.failures() + 1;
            Instant until = failures >= MAX_FAILURES ? now.plus(BLOCK) : null;
            return new Entry(failures, old.first(), until);
        });
        if (entries.size() > 10_000) entries.entrySet().removeIf(e -> now.isAfter(e.getValue().first().plus(WINDOW.plus(BLOCK))));
    }

    public void succeeded(String username) {
        entries.remove(key(username));
    }

    public String message(long minutes) {
        return "Bạn đã nhập sai quá nhiều lần. Vui lòng thử lại sau " + minutes + " phút.";
    }
}
