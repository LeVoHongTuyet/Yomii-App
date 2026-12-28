package com.yomii_app.backend.controller;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

// Thống kê (GA1): người dùng mới, lượt xem, truyện mới, chương mới theo ngày, tuần, tháng.
// Doanh thu thêm sau khi có thanh toán.
@Controller
public class StatsController {
    public record Bar(String label, long value, int percent) {}
    public record Series(String key, String title, String icon, String tone, long total, List<Bar> bars) {}

    private final EntityManager entities;

    public StatsController(EntityManager entities) {
        this.entities = entities;
    }

    @GetMapping({"/admin/stats", "/admin/stats.html"})
    public String stats(@RequestParam(defaultValue = "day") String period,
                        @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate to,
                        Model model) {
        unlockRevenue(from, to, model);
        if (!List.of("day", "week", "month").contains(period)) period = "day";
        List<LocalDate> starts = buckets(period, LocalDate.now());
        LocalDate first = starts.getFirst();
        Function<LocalDate, LocalDate> bucketOf = bucketFunction(period);

        List<LocalDateTime> users = entities.createQuery(
                "select u.createAt from User u where u.createAt >= :from and u.deletedAt is null", LocalDateTime.class)
                .setParameter("from", first.atStartOfDay()).getResultList();
        List<LocalDateTime> stories = entities.createQuery(
                "select s.createAt from Story s where s.createAt >= :from and s.deletedAt is null", LocalDateTime.class)
                .setParameter("from", first.atStartOfDay()).getResultList();
        List<LocalDateTime> chapters = entities.createQuery("""
                select c.publishedAt from Chapter c where c.publishedAt >= :from and c.deletedAt is null
                  and c.isPublished = true
                """, LocalDateTime.class).setParameter("from", first.atStartOfDay()).getResultList();
        List<Object[]> views = entities.createQuery(
                "select v.day, sum(v.views) from StoryViewDay v where v.day >= :from group by v.day", Object[].class)
                .setParameter("from", first).getResultList();

        // Doanh thu (TT2): tiền nạp xu và mua gói tháng (GM23) thành công, tính theo lúc VNPay xác nhận
        List<Object[]> paid = entities.createQuery("""
                select t.completedAt, t.amount from CoinTransaction t
                where t.type in ('TOPUP', 'VIP') and t.status = 'SUCCESS' and t.completedAt >= :from""", Object[].class)
                .setParameter("from", first.atStartOfDay()).getResultList();
        Map<LocalDate, Long> revenue = empty(starts);
        for (Object[] row : paid) {
            if (row[0] != null && row[1] != null) {
                revenue.computeIfPresent(bucketOf.apply(((LocalDateTime) row[0]).toLocalDate()), (k, v) -> v + ((Number) row[1]).longValue());
            }
        }

        Map<LocalDate, Long> viewTotals = empty(starts);
        for (Object[] row : views) viewTotals.merge(bucketOf.apply((LocalDate) row[0]), ((Number) row[1]).longValue(), Long::sum);

        model.addAttribute("period", period);
        model.addAttribute("series", List.of(
                series("views", "Lượt xem", "bi-eye", "tone-orange", viewTotals, period),
                series("users", "Người dùng mới", "bi-person-plus", "tone-green", count(starts, users, bucketOf), period),
                series("stories", "Truyện mới", "bi-journal-plus", "tone-purple", count(starts, stories, bucketOf), period),
                series("chapters", "Chương mới đăng", "bi-collection", "tone-blue", count(starts, chapters, bucketOf), period),
                series("revenue", "Doanh thu nạp xu (đ)", "bi-cash-coin", "tone-green", revenue, period)));
        model.addAttribute("rangeText", switch (period) {
            case "week" -> "12 tuần gần nhất";
            case "month" -> "12 tháng gần nhất";
            default -> "14 ngày gần nhất";
        });
        return "admin/stats";
    }

    // GA15: truyện và chương được mở khóa nhiều nhất, xu thu được trong khoảng ngày (mặc định 30 ngày gần nhất)
    public record Earning(Long id, String title, String detail, long unlocks, long coins) {}

    void unlockRevenue(LocalDate from, LocalDate to, Model model) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            LocalDate swap = start;
            start = end;
            end = swap;
        }
        if (start.isBefore(end.minusYears(2))) start = end.minusYears(2);
        LocalDateTime a = start.atStartOfDay();
        LocalDateTime b = end.plusDays(1).atStartOfDay();
        List<Earning> topStories = entities.createQuery("""
                        select s.id, s.title, s.authorName, count(u), sum(u.coins)
                        from ChapterUnlock u join u.chapter c join c.story s
                        where u.createAt >= :a and u.createAt < :b
                        group by s.id, s.title, s.authorName order by sum(u.coins) desc, count(u) desc""", Object[].class)
                .setParameter("a", a).setParameter("b", b).setMaxResults(10).getResultList().stream()
                .map(r -> new Earning((Long) r[0], (String) r[1], (String) r[2], ((Number) r[3]).longValue(), num(r[4]))).toList();
        List<Earning> topChapters = entities.createQuery("""
                        select c.id, s.title, c.chapterNumber, count(u), sum(u.coins)
                        from ChapterUnlock u join u.chapter c join c.story s
                        where u.createAt >= :a and u.createAt < :b
                        group by c.id, s.title, c.chapterNumber order by count(u) desc, sum(u.coins) desc""", Object[].class)
                .setParameter("a", a).setParameter("b", b).setMaxResults(10).getResultList().stream()
                .map(r -> new Earning((Long) r[0], (String) r[1], "Chương " + r[2], ((Number) r[3]).longValue(), num(r[4]))).toList();
        Object[] totals = entities.createQuery("""
                        select count(u), coalesce(sum(u.coins), 0) from ChapterUnlock u where u.createAt >= :a and u.createAt < :b""", Object[].class)
                .setParameter("a", a).setParameter("b", b).getSingleResult();
        model.addAttribute("earnFrom", start);
        model.addAttribute("earnTo", end);
        model.addAttribute("topStories", topStories);
        model.addAttribute("topChapters", topChapters);
        model.addAttribute("unlockCount", ((Number) totals[0]).longValue());
        model.addAttribute("unlockCoins", ((Number) totals[1]).longValue());
        // GM24: xu người đọc tặng truyện trong cùng khoảng ngày (unlocks = số lượt tặng)
        List<Earning> topDonated = entities.createQuery("""
                        select s.id, s.title, s.authorName, count(t), -sum(t.coins)
                        from CoinTransaction t, Story s
                        where t.storyId = s.id and t.type = 'DONATE' and t.status = 'SUCCESS' and t.createAt >= :a and t.createAt < :b
                        group by s.id, s.title, s.authorName order by -sum(t.coins) desc, count(t) desc""", Object[].class)
                .setParameter("a", a).setParameter("b", b).setMaxResults(10).getResultList().stream()
                .map(r -> new Earning((Long) r[0], (String) r[1], (String) r[2], ((Number) r[3]).longValue(), num(r[4]))).toList();
        model.addAttribute("topDonated", topDonated);
        model.addAttribute("donatedCoins", topDonated.stream().mapToLong(Earning::coins).sum());
    }

    private static long num(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    // Ngày bắt đầu của từng cột, cũ trước mới sau
    static List<LocalDate> buckets(String period, LocalDate today) {
        List<LocalDate> list = new ArrayList<>();
        switch (period) {
            case "week" -> {
                LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                for (int i = 11; i >= 0; i--) list.add(monday.minusWeeks(i));
            }
            case "month" -> {
                LocalDate firstDay = today.withDayOfMonth(1);
                for (int i = 11; i >= 0; i--) list.add(firstDay.minusMonths(i));
            }
            default -> {
                for (int i = 13; i >= 0; i--) list.add(today.minusDays(i));
            }
        }
        return list;
    }

    static Function<LocalDate, LocalDate> bucketFunction(String period) {
        return switch (period) {
            case "week" -> d -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "month" -> d -> d.withDayOfMonth(1);
            default -> d -> d;
        };
    }

    private static Map<LocalDate, Long> empty(List<LocalDate> starts) {
        Map<LocalDate, Long> map = new LinkedHashMap<>();
        starts.forEach(s -> map.put(s, 0L));
        return map;
    }

    private static Map<LocalDate, Long> count(List<LocalDate> starts, List<LocalDateTime> times,
                                              Function<LocalDate, LocalDate> bucketOf) {
        Map<LocalDate, Long> map = empty(starts);
        for (LocalDateTime time : times) {
            if (time != null) map.computeIfPresent(bucketOf.apply(time.toLocalDate()), (k, v) -> v + 1);
        }
        return map;
    }

    private static Series series(String key, String title, String icon, String tone, Map<LocalDate, Long> values, String period) {
        long max = values.values().stream().mapToLong(Long::longValue).max().orElse(0);
        DateTimeFormatter format = DateTimeFormatter.ofPattern("month".equals(period) ? "MM/yy" : "dd/MM");
        List<Bar> bars = new ArrayList<>();
        values.forEach((day, value) -> bars.add(new Bar(day.format(format), value,
                max == 0 ? 0 : (int) Math.max(value > 0 ? 3 : 0, Math.round(value * 100.0 / max)))));
        return new Series(key, title, icon, tone, values.values().stream().mapToLong(Long::longValue).sum(), bars);
    }
}
