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
