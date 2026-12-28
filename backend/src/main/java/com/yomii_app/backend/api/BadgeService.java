package com.yomii_app.backend.api;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

// GM19 + GM27: luật huy hiệu dùng chung cho trang thành tích và huy hiệu cạnh tên khi bình luận
@Service
public class BadgeService {
    public record Def(String key, String title, String description, String metric, long target) {}
    public record Stats(long chapters, int bestStreak, long comments) {
        long value(String metric) {
            return switch (metric) {
                case "streak" -> bestStreak;
                case "comments" -> comments;
                default -> chapters;
            };
        }
    }
    public record Shown(String key, String title) {}

    public static final List<Def> DEFS = List.of(
            new Def("first", "Chương đầu tiên", "Đọc xong 1 chương", "chapters", 1),
            new Def("ch10", "Khởi động", "Đọc 10 chương", "chapters", 10),
            new Def("ch100", "Mọt truyện", "Đọc 100 chương", "chapters", 100),
            new Def("ch500", "Cày không nghỉ", "Đọc 500 chương", "chapters", 500),
            new Def("streak3", "Đều đặn", "Đọc 3 ngày liên tiếp", "streak", 3),
            new Def("streak7", "Một tuần bền bỉ", "Đọc 7 ngày liên tiếp", "streak", 7),
            new Def("streak30", "Tháng chăm chỉ", "Đọc 30 ngày liên tiếp", "streak", 30),
            new Def("comment10", "Hay bình luận", "Viết 10 bình luận", "comments", 10));

    // Người dùng chưa chọn thì hiện huy hiệu khó nhất đã đạt. "Chương đầu tiên" ai cũng có nên không tự hiện.
    static final List<String> RANK = List.of("ch500", "streak30", "ch100", "streak7", "comment10", "ch10", "streak3");

    private final EntityManager entities;

    public BadgeService(EntityManager entities) {
        this.entities = entities;
    }

    public static Optional<Def> def(String key) {
        return DEFS.stream().filter(d -> d.key().equals(key)).findFirst();
    }

    public static boolean earned(Def def, Stats stats) {
        return stats.value(def.metric()) >= def.target();
    }

    // Chuỗi ngày đọc liên tiếp dài nhất; days đã sắp tăng dần, không trùng
    public static int bestStreak(List<LocalDate> days) {
        int best = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate day : days) {
            run = previous != null && previous.plusDays(1).equals(day) ? run + 1 : 1;
            best = Math.max(best, run);
            previous = day;
        }
        return best;
    }

    public static Shown shown(String featured, Stats stats) {
        if (featured != null) {
            var chosen = def(featured).filter(d -> earned(d, stats));
            if (chosen.isPresent()) return new Shown(chosen.get().key(), chosen.get().title());
        }
        for (String key : RANK) {
            Def d = def(key).orElseThrow();
            if (earned(d, stats)) return new Shown(d.key(), d.title());
        }
        return null;
    }

    // Tính một lần cho cả trang bình luận (tối đa 50 người): 3 truy vấn thay vì 3 truy vấn mỗi người
    public Map<String, Shown> shownFor(Collection<String> userIds) {
        if (userIds.isEmpty()) return Map.of();
        List<String> ids = List.copyOf(new HashSet<>(userIds));
        Map<String, Long> chapters = new HashMap<>();
        entities.createQuery("""
                        select d.userId, count(distinct d.chapterId) from DailyRead d where d.userId in :ids group by d.userId""",
                        Object[].class).setParameter("ids", ids).getResultList()
                .forEach(r -> chapters.put((String) r[0], ((Number) r[1]).longValue()));
        Map<String, Long> comments = new HashMap<>();
        entities.createQuery("""
                        select c.user.id, count(c) from Comment c where c.user.id in :ids and c.deletedAt is null group by c.user.id""",
                        Object[].class).setParameter("ids", ids).getResultList()
                .forEach(r -> comments.put((String) r[0], ((Number) r[1]).longValue()));
        Map<String, List<LocalDate>> days = new HashMap<>();
        entities.createQuery("""
                        select distinct d.userId, d.day from DailyRead d where d.userId in :ids order by d.userId, d.day""",
                        Object[].class).setParameter("ids", ids).getResultList()
                .forEach(r -> days.computeIfAbsent((String) r[0], k -> new ArrayList<>()).add((LocalDate) r[1]));
        Map<String, String> featured = new HashMap<>();
        entities.createQuery("select u.id, u.featuredBadge from User u where u.id in :ids and u.featuredBadge is not null",
                        Object[].class).setParameter("ids", ids).getResultList()
                .forEach(r -> featured.put((String) r[0], (String) r[1]));
        Map<String, Shown> result = new HashMap<>();
        for (String id : ids) {
            Stats stats = new Stats(chapters.getOrDefault(id, 0L), bestStreak(days.getOrDefault(id, List.of())),
                    comments.getOrDefault(id, 0L));
            Shown shown = shown(featured.get(id), stats);
            if (shown != null) result.put(id, shown);
        }
        return result;
    }
}
