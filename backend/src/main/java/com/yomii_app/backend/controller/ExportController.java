package com.yomii_app.backend.controller;

import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Xuất dữ liệu (GA10): file CSV UTF-8 có BOM, mở thẳng bằng Excel không lỗi dấu tiếng Việt.
// Giao dịch thêm sau khi có ví xu.
@Controller
public class ExportController {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final EntityManager entities;

    public ExportController(EntityManager entities) {
        this.entities = entities;
    }

    @GetMapping("/admin/export/stories.csv")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> stories() {
        List<Story> list = entities.createQuery(
                "select s from Story s where s.deletedAt is null order by s.id", Story.class).getResultList();
        Map<Long, Long> chapters = counts("""
                select c.story.id, count(c) from Chapter c where c.deletedAt is null and c.isPublished = true
                group by c.story.id""");
        Map<Long, Long> favorites = counts("""
                select f.story.id, count(f) from Favorite f where f.deletedAt is null group by f.story.id""");
        Map<Long, Object[]> ratings = new HashMap<>();
        entities.createQuery("select r.story.id, avg(r.score), count(r) from Rating r group by r.story.id", Object[].class)
                .getResultList().forEach(r -> ratings.put((Long) r[0], r));

        StringBuilder csv = new StringBuilder();
        row(csv, "ID", "Tên truyện", "Tác giả", "Loại", "Tình trạng", "Xuất bản", "Số chương đã đăng",
                "Lượt xem", "Lượt yêu thích", "Điểm đánh giá", "Số đánh giá", "Ngày tạo");
        for (Story s : list) {
            Object[] rating = ratings.get(s.getId());
            row(csv, s.getId(), s.getTitle(), s.getAuthorName(),
                    "NOVEL".equals(s.getType()) ? "Truyện chữ" : "Truyện tranh", s.getStatus(),
                    Boolean.TRUE.equals(s.getPublished()) ? "Đã đăng" : "Bản nháp",
                    chapters.getOrDefault(s.getId(), 0L), s.getViewCount() == null ? 0 : s.getViewCount(),
                    favorites.getOrDefault(s.getId(), 0L),
                    rating == null ? "" : String.format("%.1f", ((Number) rating[1]).doubleValue()).replace('.', ','),
                    rating == null ? 0 : rating[2],
                    s.getCreateAt() == null ? "" : s.getCreateAt().format(DATE_TIME));
        }
        return file("truyen", csv);
    }

    @GetMapping("/admin/export/users.csv")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> users() {
        List<User> list = entities.createQuery(
                "select u from User u where u.deletedAt is null order by u.username", User.class).getResultList();
        StringBuilder csv = new StringBuilder();
        row(csv, "Tên đăng nhập", "Email", "Họ", "Tên", "Ngày sinh", "Vai trò", "Số xu", "Khóa đến", "Lý do khóa", "Ngày tạo");
        for (User u : list) {
            row(csv, u.getUsername(), u.getEmail(), u.getLastName(), u.getFirstName(),
                    u.getDob() == null ? "" : u.getDob().format(DATE),
                    UserController.ROLE_NAMES.getOrDefault(u.getRole(), u.getRole()), u.getCoins(),
                    !u.isLocked() ? "" : u.isLockedForever() ? "Vĩnh viễn" : u.getLockedUntil().format(DATE_TIME),
                    u.isLocked() ? u.getLockReason() : "",
                    u.getCreateAt() == null ? "" : u.getCreateAt().format(DATE_TIME));
        }
        return file("nguoi-dung", csv);
    }

    // Giao dịch xu, cùng bộ lọc với trang Giao dịch (TT6, GA10)
    @GetMapping("/admin/export/transactions.csv")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> transactions(
            @org.springframework.web.bind.annotation.RequestParam(required = false) String user,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String type,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String status,
            @org.springframework.web.bind.annotation.RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate from,
            @org.springframework.web.bind.annotation.RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate to) {
        var filter = new TransactionController.Filter(user == null || user.isBlank() ? null : user.strip(),
                TransactionController.TYPES.containsKey(type) ? type : null,
                TransactionController.STATUSES.containsKey(status) ? status : null, from, to);
        StringBuilder csv = new StringBuilder();
        row(csv, "ID", "Thời gian", "Người dùng", "Loại", "Trạng thái", "Xu", "Số dư sau", "Số tiền (đ)", "Gói",
                "Mã giao dịch", "Mã VNPay", "Ngân hàng", "Mã phản hồi", "Chương", "Lý do", "Người điều chỉnh", "Hoàn tất");
        for (var t : TransactionController.find(entities, filter, 100_000)) {
            row(csv, t.getId(), t.getCreateAt() == null ? "" : t.getCreateAt().format(DATE_TIME), t.getUsername(),
                    t.typeName(), t.statusName(), t.getCoins(), t.getBalanceAfter(), t.getAmount(), t.getPackName(),
                    t.getTxnRef(), t.getGatewayRef(), t.getBankCode(), t.getResponseCode(), t.getChapterLabel(),
                    t.getNote(), t.getActor(), t.getCompletedAt() == null ? "" : t.getCompletedAt().format(DATE_TIME));
        }
        return file("giao-dich", csv);
    }

    // GA20: doanh thu theo truyện (mở khóa chương + ủng hộ) trong khoảng ngày, mặc định 30 ngày gần nhất như trang Thống kê
    @GetMapping("/admin/export/revenue.csv")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> revenue(
            @org.springframework.web.bind.annotation.RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate from,
            @org.springframework.web.bind.annotation.RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate[] range = range(from, to);
        var a = range[0].atStartOfDay();
        var b = range[1].plusDays(1).atStartOfDay();
        // id -> [tên, tác giả, lượt mở, xu mở, lượt ủng hộ, xu ủng hộ]
        Map<Long, Object[]> rows = new java.util.LinkedHashMap<>();
        entities.createQuery("""
                        select s.id, s.title, s.authorName, count(u), coalesce(sum(u.coins), 0)
                        from ChapterUnlock u join u.chapter c join c.story s
                        where u.createAt >= :a and u.createAt < :b
                        group by s.id, s.title, s.authorName""", Object[].class)
                .setParameter("a", a).setParameter("b", b).getResultList()
                .forEach(r -> rows.put((Long) r[0], new Object[]{r[1], r[2], num(r[3]), num(r[4]), 0L, 0L}));
        entities.createQuery("""
                        select s.id, s.title, s.authorName, count(t), coalesce(-sum(t.coins), 0)
                        from CoinTransaction t, Story s
                        where t.storyId = s.id and t.type = 'DONATE' and t.status = 'SUCCESS' and t.createAt >= :a and t.createAt < :b
                        group by s.id, s.title, s.authorName""", Object[].class)
                .setParameter("a", a).setParameter("b", b).getResultList()
                .forEach(r -> {
                    Object[] row = rows.computeIfAbsent((Long) r[0], k -> new Object[]{r[1], r[2], 0L, 0L, 0L, 0L});
                    row[4] = num(r[3]);
                    row[5] = num(r[4]);
                });
        List<Map.Entry<Long, Object[]>> sorted = rows.entrySet().stream()
                .sorted((x, y) -> Long.compare(total(y.getValue()), total(x.getValue()))).toList();
        StringBuilder csv = new StringBuilder();
        row(csv, "Doanh thu theo truyện từ " + range[0].format(DATE) + " đến " + range[1].format(DATE));
        row(csv, "ID", "Tên truyện", "Tác giả", "Lượt mở khóa", "Xu mở khóa", "Lượt ủng hộ", "Xu ủng hộ", "Tổng xu");
        long[] sum = new long[4];
        for (var entry : sorted) {
            Object[] r = entry.getValue();
            row(csv, entry.getKey(), r[0], r[1], r[2], r[3], r[4], r[5], total(r));
            for (int i = 0; i < 4; i++) sum[i] += (Long) r[i + 2];
        }
        row(csv, "", "Tổng cộng", "", sum[0], sum[1], sum[2], sum[3], sum[1] + sum[3]);
        return file("doanh-thu-truyen-" + range[0] + "-" + range[1], csv);
    }

    // GA20: giao dịch nạp tiền thành công (nạp xu và gói tháng) theo khoảng ngày hoàn tất
    @GetMapping("/admin/export/topups.csv")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> topups(
            @org.springframework.web.bind.annotation.RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate from,
            @org.springframework.web.bind.annotation.RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate[] range = range(from, to);
        var list = entities.createQuery("""
                        select t from CoinTransaction t
                        where t.type in ('TOPUP', 'VIP') and t.status = 'SUCCESS'
                        and coalesce(t.completedAt, t.createAt) >= :a and coalesce(t.completedAt, t.createAt) < :b
                        order by coalesce(t.completedAt, t.createAt), t.id""", com.yomii_app.backend.entity.CoinTransaction.class)
                .setParameter("a", range[0].atStartOfDay()).setParameter("b", range[1].plusDays(1).atStartOfDay())
                .getResultList();
        StringBuilder csv = new StringBuilder();
        row(csv, "Giao dịch nạp tiền từ " + range[0].format(DATE) + " đến " + range[1].format(DATE));
        row(csv, "ID", "Hoàn tất", "Người dùng", "Loại", "Gói", "Số tiền (đ)", "Xu", "Mã giao dịch", "Mã VNPay", "Ngân hàng");
        long amount = 0;
        long coins = 0;
        for (var t : list) {
            var time = t.getCompletedAt() != null ? t.getCompletedAt() : t.getCreateAt();
            row(csv, t.getId(), time == null ? "" : time.format(DATE_TIME), t.getUsername(), t.typeName(), t.getPackName(),
                    t.getAmount(), t.getCoins(), t.getTxnRef(), t.getGatewayRef(), t.getBankCode());
            amount += t.getAmount() == null ? 0 : t.getAmount();
            coins += t.getCoins() == null ? 0 : t.getCoins();
        }
        row(csv, "", "Tổng cộng", list.size() + " giao dịch", "", "", amount, coins, "", "", "");
        return file("nap-tien-" + range[0] + "-" + range[1], csv);
    }

    // Giống trang Thống kê: thiếu ngày thì lấy 30 ngày gần nhất, đảo nếu nhập ngược, tối đa 2 năm
    static LocalDate[] range(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            LocalDate swap = start;
            start = end;
            end = swap;
        }
        if (start.isBefore(end.minusYears(2))) start = end.minusYears(2);
        return new LocalDate[]{start, end};
    }

    private static long total(Object[] row) {
        return (Long) row[3] + (Long) row[5];
    }

    private static long num(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private Map<Long, Long> counts(String query) {
        Map<Long, Long> map = new HashMap<>();
        entities.createQuery(query, Object[].class).getResultList()
                .forEach(r -> map.put((Long) r[0], ((Number) r[1]).longValue()));
        return map;
    }

    static void row(StringBuilder csv, Object... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) csv.append(',');
            csv.append(cell(values[i]));
        }
        csv.append("\r\n");
    }

    // Bọc ngoặc kép khi cần; chặn công thức Excel (=, +, -, @) trong dữ liệu người dùng nhập
    static String cell(Object value) {
        if (value == null) return "";
        String text = value.toString();
        if (!(value instanceof Number) && !text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) text = "'" + text;
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            text = "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private static ResponseEntity<byte[]> file(String name, StringBuilder csv) {
        byte[] body = ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);
        String fileName = "yomii-" + name + "-" + LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }
}
