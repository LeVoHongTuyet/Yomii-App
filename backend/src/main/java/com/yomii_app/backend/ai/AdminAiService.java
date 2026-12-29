package com.yomii_app.backend.ai;

import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.CoinTransaction;
import com.yomii_app.backend.entity.Report;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.TopupComplaint;
import com.yomii_app.backend.repository.ChapterRepository;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static com.yomii_app.backend.ai.ReaderAiService.text;

// Trợ lý AI cho trang quản trị. AI chỉ gợi ý, người quản trị vẫn là người bấm lưu/duyệt.
//   AA2 gợi ý mô tả và thể loại, AA3 kiểm tra chương trước khi đăng,
//   AA4 tóm tắt báo cáo vi phạm và khiếu nại nạp xu, AA5 báo cáo tuần bằng lời.
@Service
public class AdminAiService {
    static final int DESCRIPTION_MAX = 255;
    static final int SHORT_CHAPTER = 500;

    private static final String STORY = """
            Bạn giúp biên tập viên ứng dụng đọc truyện Yomii viết phần mô tả truyện và chọn thể loại. \
            Mô tả tiếng Việt hấp dẫn, không tiết lộ kết truyện, TỐI ĐA 230 ký tự. Chỉ chọn thể loại trong danh sách \
            được đưa (theo id), 1-3 thể loại hợp nhất. Gợi ý thêm 3-5 tag ngắn (chữ thường). Trả về JSON đúng dạng \
            {"description":"...","categoryIds":[1,2],"tags":["..."]}.""";
    private static final String COVER = """
            Bạn kiểm duyệt ảnh bìa truyện cho ứng dụng đọc truyện Yomii (người đọc từ 13 tuổi). Xem ảnh và trả JSON: \
            {"verdict": "ok" | "review" | "reject", "summary": "1 câu tiếng Việt mô tả ảnh", \
            "issues": ["vấn đề ngắn gọn, tiếng Việt"]}. reject: khỏa thân, tình dục, máu me ghê rợn, ma túy, \
            biểu tượng thù ghét, thông tin cá nhân (số điện thoại, mã QR lạ), quảng cáo cờ bạc. review: hở hang, bạo lực nhẹ, \
            ảnh mờ/vỡ, có logo hoặc hình nhân vật nổi tiếng của thương hiệu khác (có thể vi phạm bản quyền), chữ không liên quan. \
            ok khi không có vấn đề. Chỉ nêu điều thấy được trong ảnh.""";

    private static final String CHAPTER = """
            Bạn soát lỗi chương truyện tiếng Việt trước khi đăng. Tìm: lỗi chính tả/gõ sai (nêu từ sai và từ đúng), \
            câu bị lặp hay đứt đoạn, và dấu hiệu dán nhầm (nội dung không khớp mạch truyện so với đoạn cuối chương trước, \
            hoặc lẫn nội dung không phải truyện như quảng cáo, mã HTML). CHỈ báo lỗi chắc chắn sai; KHÔNG báo từ cổ, \
            từ địa phương, cách viết của tác giả kinh điển hay câu văn chỉ khác văn phong. Không có lỗi thì để issues rỗng. \
            Tối đa 10 vấn đề quan trọng nhất. Trả về JSON đúng dạng \
            {"summary":"nhận xét chung 1 câu","issues":[{"type":"spelling|repeat|mismatch|other","text":"đoạn có vấn đề","suggestion":"cách sửa"}]}.""";
    private static final String REPORT = """
            Bạn hỗ trợ kiểm duyệt viên xử lý báo cáo vi phạm trong ứng dụng đọc truyện. Đọc thông tin báo cáo, \
            tóm tắt ngắn và đề xuất MỘT hướng xử lý: "hide" (ẩn bình luận và xử lý), "resolve" (đánh dấu đã xử lý, \
            cần người xem lại truyện), hoặc "dismiss" (bỏ qua vì không vi phạm). Trả về JSON đúng dạng \
            {"summary":"tóm tắt 1-2 câu","action":"hide|resolve|dismiss","reason":"lý do ngắn"}. Viết tiếng Việt.""";
    private static final String COMPLAINT = """
            Bạn hỗ trợ quản trị viên xử lý khiếu nại nạp xu qua VNPay. Đọc thông tin giao dịch và lời khiếu nại, \
            tóm tắt và đề xuất "approve" (duyệt, cộng xu) hoặc "reject" (từ chối), kèm câu trả lời lịch sự gửi người dùng. \
            Giao dịch đã thành công (đã cộng xu) thì thường từ chối và giải thích. Mã phản hồi VNPay 00 là thành công, \
            24 là khách hủy. Trả về JSON đúng dạng {"summary":"...","action":"approve|reject","reason":"...","reply":"..."}. Viết tiếng Việt.""";
    private static final String WEEKLY = """
            Bạn viết báo cáo tuần ngắn cho quản trị viên ứng dụng đọc truyện Yomii từ số liệu được đưa. \
            Viết 4-6 câu tiếng Việt tự nhiên: so sánh với tuần trước bằng phần trăm khi có số liệu, nêu truyện nổi bật, \
            điểm đáng chú ý và 1 gợi ý hành động. Không bịa số. Không dùng markdown.""";

    public record StorySuggestion(String description, List<Long> categoryIds, List<String> categoryNames, List<String> tags) {}
    public record Issue(String type, String text, String suggestion) {}
    public record ChapterCheck(String summary, List<Issue> issues) {}
    public record Advice(String summary, String action, String actionLabel, String reason, String reply) {}
    public record Weekly(String text, Map<String, String> numbers) {}
    public record CoverCheck(String verdict, String summary, List<String> issues) {}

    private final EntityManager entities;
    private final ChapterRepository chapters;
    private final GeminiClient gemini;
    private final AiQuota quota;
    private final AiCache<Object> cache = new AiCache<>(200);

    public AdminAiService(EntityManager entities, ChapterRepository chapters, GeminiClient gemini, AiQuota quota) {
        this.entities = entities;
        this.chapters = chapters;
        this.gemini = gemini;
        this.quota = quota;
    }

    public boolean enabled() {
        return gemini.enabled();
    }

    // ---------- AA2 ----------
    @Transactional(readOnly = true)
    public StorySuggestion suggestStory(String actor, Long storyId, String title, String author, String type, String current) {
        ready();
        String name = title == null ? "" : title.strip();
        if (name.isEmpty()) throw bad("Nhập tên truyện trước rồi bấm gợi ý.");
        List<Category> categories = entities.createQuery(
                "select c from Category c where c.deletedAt is null and c.status = true order by c.name", Category.class).getResultList();
        if (categories.isEmpty()) throw bad("Chưa có thể loại nào đang hoạt động.");
        StringBuilder prompt = new StringBuilder("Tên truyện: ").append(name)
                .append("\nTác giả: ").append(author == null ? "" : author.strip())
                .append("\nLoại: ").append("COMIC".equals(type) ? "truyện tranh" : "truyện chữ")
                .append("\nMô tả hiện có: ").append(current == null ? "" : current.strip())
                .append("\nDanh sách thể loại (id: tên): ");
        categories.forEach(c -> prompt.append(c.getId()).append(": ").append(c.getName()).append("; "));
        if (storyId != null) {
            // Vài chương đầu đã có nội dung giúp AI hiểu truyện
            int used = 0;
            for (Chapter c : chapters.findByStory_IdAndDeletedAtIsNullOrderByChapterNumberAsc(storyId)) {
                if (c.getContent() == null || c.getContent().isBlank()) continue;
                String body = c.getContent().strip();
                body = body.substring(0, Math.min(body.length(), 4_000));
                prompt.append("\n\n### Chương ").append(c.getChapterNumber()).append("\n").append(body);
                if ((used += body.length()) >= 8_000) break;
            }
        }
        Object json = run(actor, () -> gemini.generateJson(STORY, prompt.toString()));
        if (!(json instanceof Map<?, ?> m)) throw aiFailed();
        String description = text(m.get("description"), DESCRIPTION_MAX);
        Map<Long, String> names = new HashMap<>();
        categories.forEach(c -> names.put(c.getId(), c.getName()));
        Set<Long> ids = new LinkedHashSet<>();
        if (m.get("categoryIds") instanceof List<?> list) {
            for (Object id : list) {
                try {
                    long value = Long.parseLong(String.valueOf(id).strip());
                    if (names.containsKey(value)) ids.add(value);
                } catch (NumberFormatException ignored) {
                    // id AI tự bịa thì bỏ
                }
                if (ids.size() >= 3) break;
            }
        }
        List<String> tags = new ArrayList<>();
        if (m.get("tags") instanceof List<?> list) {
            for (Object tag : list) {
                String t = text(tag, 30).toLowerCase(Locale.ROOT);
                if (!t.isEmpty() && !tags.contains(t)) tags.add(t);
                if (tags.size() >= 5) break;
            }
        }
        return new StorySuggestion(description, List.copyOf(ids), ids.stream().map(names::get).toList(), tags);
    }

    // ---------- AA3 ----------
    @Transactional(readOnly = true)
    public ChapterCheck checkChapter(String actor, Long storyId, Long chapterId, Long number, String content) {
        String body = content == null ? "" : content.strip();
        if (body.isEmpty()) throw bad("Chương chưa có nội dung để kiểm tra.");
        List<Issue> issues = new ArrayList<>(ruleIssues(body));
        // Trùng nội dung với chương khác của cùng truyện (dán nhầm chương)
        Chapter previous = null;
        if (storyId != null) {
            String head = fingerprint(body);
            for (Chapter c : chapters.findByStory_IdAndDeletedAtIsNullOrderByChapterNumberAsc(storyId)) {
                if (c.getId().equals(chapterId) || c.getContent() == null || c.getContent().isBlank()) continue;
                if (!head.isEmpty() && head.equals(fingerprint(c.getContent()))) {
                    issues.add(new Issue("mismatch", "Nội dung giống chương " + c.getChapterNumber(),
                            "Kiểm tra xem có dán nhầm nội dung chương " + c.getChapterNumber() + " không."));
                }
                if (number != null && c.getChapterNumber() < number) previous = c;
            }
        }
        String summary = issues.isEmpty() ? "Không thấy lỗi cơ bản." : "Có " + issues.size() + " điểm cần xem lại.";
        if (gemini.enabled()) {
            String prev = previous == null ? "" : previous.getContent().strip();
            String prompt = (prev.isEmpty() ? "" : "Đoạn cuối chương trước (chương " + previous.getChapterNumber() + "):\n"
                    + prev.substring(Math.max(0, prev.length() - 1_500)) + "\n\n")
                    + "Chương cần kiểm tra" + (number == null ? "" : " (chương " + number + ")") + ":\n"
                    + body.substring(0, Math.min(body.length(), 12_000));
            Object json;
            try {
                json = run(actor, () -> gemini.generateJson(CHAPTER, prompt));
            } catch (ResponseStatusException e) {
                // AI lỗi hoặc hết lượt: vẫn trả các lỗi cơ bản đã tìm được
                return new ChapterCheck(summary + " (AI chưa kiểm tra chính tả: " + e.getReason() + ")", issues);
            }
            if (json instanceof Map<?, ?> m) {
                if (m.get("issues") instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof Map<?, ?> i && !text(i.get("text"), 200).isEmpty()) {
                            issues.add(new Issue(text(i.get("type"), 20), text(i.get("text"), 200), text(i.get("suggestion"), 200)));
                        }
                        if (issues.size() >= 15) break;
                    }
                }
                String said = text(m.get("summary"), 300);
                if (!said.isEmpty()) summary = said;
            }
        }
        return new ChapterCheck(summary, issues);
    }

    // Kiểm tra không cần AI: chương quá ngắn, đoạn văn lặp lại
    static List<Issue> ruleIssues(String body) {
        List<Issue> issues = new ArrayList<>();
        if (body.length() < SHORT_CHAPTER) {
            issues.add(new Issue("short", "Chương chỉ có " + body.length() + " ký tự",
                    "Chương khá ngắn, kiểm tra xem đã dán đủ nội dung chưa."));
        }
        Map<String, Integer> seen = new HashMap<>();
        for (String paragraph : body.split("\\n\\s*\\n|\\n")) {
            String p = paragraph.strip();
            if (p.length() < 40) continue;
            if (seen.merge(p, 1, Integer::sum) == 2) {
                issues.add(new Issue("repeat", p.length() > 120 ? p.substring(0, 120) + "…" : p, "Đoạn này xuất hiện nhiều lần, xóa bớt bản lặp."));
            }
        }
        return issues;
    }

    private static String fingerprint(String content) {
        String s = content.replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
        return s.length() < 200 ? "" : s.substring(0, 300 > s.length() ? s.length() : 300);
    }

    // ---------- AA4 ----------
    @Transactional(readOnly = true)
    public Advice adviseReport(String actor, Long reportId) {
        ready();
        Report report = entities.find(Report.class, reportId);
        if (report == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy báo cáo.");
        StringBuilder info = new StringBuilder();
        info.append("Lý do báo cáo: ").append(report.getReason()).append("\nGhi chú người báo cáo: ")
                .append(report.getNote() == null ? "(không có)" : report.getNote());
        if (report.getComment() != null) {
            info.append("\nĐối tượng: bình luận của ").append(report.getComment().getUser().getUsername())
                    .append(" trong truyện \"").append(report.getComment().getStory().getTitle()).append("\"")
                    .append("\nNội dung bình luận: ").append(report.getComment().getContent())
                    .append(Boolean.TRUE.equals(report.getComment().getStatus()) ? "" : "\n(Bình luận đang bị ẩn)");
        } else if (report.getReviewId() != null) {
            info.append("\nĐối tượng: cảm nhận của ").append(report.getReviewAuthor())
                    .append(" về truyện \"").append(report.getStory().getTitle()).append("\"")
                    .append("\nNội dung cảm nhận: ").append(report.getReviewText());
        } else if (report.getStory() != null) {
            Story story = report.getStory();
            info.append("\nĐối tượng: truyện \"").append(story.getTitle()).append("\" của ").append(story.getAuthorName())
                    .append("\nMô tả truyện: ").append(text(story.getDescription(), 300));
        }
        long sameTarget = report.getComment() != null
                ? entities.createQuery("select count(r) from Report r where r.id <> :id and r.comment.id = :target", Long.class)
                        .setParameter("id", report.getId()).setParameter("target", report.getComment().getId()).getSingleResult()
                : report.getStory() == null ? 0
                : entities.createQuery("select count(r) from Report r where r.id <> :id and r.comment is null and r.story.id = :target", Long.class)
                        .setParameter("id", report.getId()).setParameter("target", report.getStory().getId()).getSingleResult();
        info.append("\nSố báo cáo khác về cùng đối tượng: ").append(sameTarget);
        if (report.getReporter() != null) {
            List<Object[]> history = entities.createQuery(
                    "select r.status, count(r) from Report r where r.reporter.id = :u and r.id <> :id group by r.status", Object[].class)
                    .setParameter("u", report.getReporter().getId()).setParameter("id", report.getId()).getResultList();
            info.append("\nLịch sử báo cáo của người báo cáo: ");
            if (history.isEmpty()) info.append("chưa có");
            history.forEach(h -> info.append(h[0]).append("=").append(h[1]).append(" "));
        }
        String key = "report|" + report.getId() + "|" + info.toString().hashCode();
        return (Advice) cache.get(key, () -> advice(run(actor, () -> gemini.generateJson(REPORT, info.toString())),
                Map.of("hide", "Ẩn bình luận và xử lý", "resolve", "Đánh dấu đã xử lý", "dismiss", "Bỏ qua")));
    }

    @Transactional(readOnly = true)
    public Advice adviseComplaint(String actor, Long complaintId) {
        ready();
        TopupComplaint complaint = entities.find(TopupComplaint.class, complaintId);
        if (complaint == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khiếu nại.");
        CoinTransaction t = complaint.getTransaction();
        DateTimeFormatter time = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        StringBuilder info = new StringBuilder("Người dùng: ").append(complaint.getUsername())
                .append("\nLời khiếu nại: ").append(complaint.getMessage())
                .append("\nGiao dịch: mã ").append(t.getTxnRef()).append(", loại ").append(t.getType())
                .append(", gói ").append(t.getPackName()).append(", số tiền ").append(t.getAmount()).append("đ, ")
                .append(t.getCoins()).append(" xu, trạng thái ").append(t.getStatus())
                .append(", mã phản hồi VNPay ").append(t.getResponseCode())
                .append(", tạo lúc ").append(t.getCreateAt() == null ? "" : t.getCreateAt().format(time))
                .append(", hoàn tất lúc ").append(t.getCompletedAt() == null ? "chưa" : t.getCompletedAt().format(time));
        long others = entities.createQuery("select count(c) from TopupComplaint c where c.userId = :u and c.id <> :id", Long.class)
                .setParameter("u", complaint.getUserId()).setParameter("id", complaint.getId()).getSingleResult();
        info.append("\nSố khiếu nại khác của người này: ").append(others);
        String key = "complaint|" + complaint.getId() + "|" + info.toString().hashCode();
        return (Advice) cache.get(key, () -> advice(run(actor, () -> gemini.generateJson(COMPLAINT, info.toString())),
                Map.of("approve", "Duyệt, cộng xu", "reject", "Từ chối")));
    }

    static Advice advice(Object json, Map<String, String> labels) {
        if (!(json instanceof Map<?, ?> m)) throw aiFailed();
        String action = text(m.get("action"), 20).toLowerCase(Locale.ROOT);
        if (!labels.containsKey(action)) action = "";
        return new Advice(text(m.get("summary"), 400), action, labels.getOrDefault(action, "Chưa rõ, cần người xem"),
                text(m.get("reason"), 300), text(m.get("reply"), 500));
    }

    // ---------- AA5 ----------
    @Transactional(readOnly = true)
    public Weekly weekly(String actor, LocalDate today) {
        ready();
        LocalDate start = today.minusDays(6);
        LocalDate before = start.minusDays(7);
        Map<String, String> numbers = new java.util.LinkedHashMap<>();
        StringBuilder data = new StringBuilder("Tuần này: ").append(start).append(" đến ").append(today)
                .append(". Tuần trước: ").append(before).append(" đến ").append(start.minusDays(1)).append(".\n");
        NumberFormat vn = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"));
        record Metric(String label, long now, long last) {}
        List<Metric> metrics = List.of(
                new Metric("Lượt xem", views(start, today), views(before, start.minusDays(1))),
                new Metric("Người dùng mới", count("select count(u) from User u where u.deletedAt is null and u.createAt >= :a and u.createAt < :b", start, today),
                        count("select count(u) from User u where u.deletedAt is null and u.createAt >= :a and u.createAt < :b", before, start.minusDays(1))),
                new Metric("Doanh thu nạp xu và gói tháng (đ)", money(start, today), money(before, start.minusDays(1))),
                new Metric("Xu mở khóa chương", coins(CoinTransaction.UNLOCK, start, today), coins(CoinTransaction.UNLOCK, before, start.minusDays(1))),
                new Metric("Xu ủng hộ truyện", coins(CoinTransaction.DONATE, start, today), coins(CoinTransaction.DONATE, before, start.minusDays(1))),
                new Metric("Chương mới đăng", count("select count(c) from Chapter c where c.deletedAt is null and c.isPublished = true and c.publishedAt >= :a and c.publishedAt < :b", start, today),
                        count("select count(c) from Chapter c where c.deletedAt is null and c.isPublished = true and c.publishedAt >= :a and c.publishedAt < :b", before, start.minusDays(1))));
        for (Metric m : metrics) {
            data.append(m.label()).append(": ").append(m.now()).append(" (tuần trước ").append(m.last()).append(")\n");
            numbers.put(m.label(), vn.format(m.now()) + " · tuần trước " + vn.format(m.last()));
        }
        List<Object[]> top = entities.createQuery("""
                select v.story.title, sum(v.views) from StoryViewDay v where v.day >= :a and v.day <= :b
                group by v.story.id, v.story.title order by sum(v.views) desc""", Object[].class)
                .setParameter("a", start).setParameter("b", today).setMaxResults(5).getResultList();
        data.append("Truyện xem nhiều tuần này: ");
        if (top.isEmpty()) data.append("chưa có số liệu");
        top.forEach(r -> data.append(r[0]).append(" (").append(r[1]).append(" lượt), "));
        String key = "weekly|" + today + "|" + data.toString().hashCode();
        String text = (String) cache.get(key, () -> run(actor, () -> gemini.generate(WEEKLY, data.toString(), false)));
        return new Weekly(text, numbers);
    }

    private long views(LocalDate from, LocalDate to) {
        Number n = entities.createQuery("select coalesce(sum(v.views), 0) from StoryViewDay v where v.day >= :a and v.day <= :b", Number.class)
                .setParameter("a", from).setParameter("b", to).getSingleResult();
        return n == null ? 0 : n.longValue();
    }

    private long count(String jpql, LocalDate from, LocalDate to) {
        return entities.createQuery(jpql, Long.class)
                .setParameter("a", from.atStartOfDay()).setParameter("b", to.plusDays(1).atStartOfDay()).getSingleResult();
    }

    private long money(LocalDate from, LocalDate to) {
        Number n = entities.createQuery("""
                select coalesce(sum(t.amount), 0) from CoinTransaction t where t.type in ('TOPUP', 'VIP')
                  and t.status = 'SUCCESS' and t.completedAt >= :a and t.completedAt < :b""", Number.class)
                .setParameter("a", from.atStartOfDay()).setParameter("b", to.plusDays(1).atStartOfDay()).getSingleResult();
        return n == null ? 0 : n.longValue();
    }

    private long coins(String type, LocalDate from, LocalDate to) {
        Number n = entities.createQuery("""
                select coalesce(sum(abs(t.coins)), 0) from CoinTransaction t where t.type = :type
                  and t.status = 'SUCCESS' and t.createAt >= :a and t.createAt < :b""", Number.class)
                .setParameter("type", type)
                .setParameter("a", from.atStartOfDay()).setParameter("b", to.plusDays(1).atStartOfDay()).getSingleResult();
        return n == null ? 0 : n.longValue();
    }

    // ---------- Dùng chung ----------
    private void ready() {
        if (!gemini.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình AI (YOMII_GEMINI_API_KEY).");
    }

    private <T> T run(String actor, Supplier<T> work) {
        quota.take("admin:" + actor, AiQuota.ADMIN_PER_HOUR);
        try {
            return work.get();
        } catch (GeminiClient.AiException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI đang bận, thử lại sau nhé.");
        }
    }

    // AI xem ảnh bìa truyện tác giả gửi lên: phù hợp, cần xem lại hay nên từ chối
    @Transactional(readOnly = true)
    public CoverCheck checkCover(String actor, Long storyId) {
        Story story = storyId == null ? null : entities.find(Story.class, storyId);
        if (story == null || story.getDeletedAt() != null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy truyện.");
        String url = story.getCoverImage();
        if (url == null || !url.matches("/uploads/covers/[A-Za-z0-9][A-Za-z0-9._-]*\\.(?i:jpg|jpeg|png)")) {
            throw bad("Truyện chưa có ảnh bìa tải lên.");
        }
        byte[] bytes;
        try {
            java.nio.file.Path dir = uploads.getUploadDirectory();
            java.nio.file.Path file = dir.resolve(url.substring("/uploads/".length())).normalize();
            if (!file.startsWith(dir)) throw bad("Đường dẫn ảnh không hợp lệ.");
            bytes = java.nio.file.Files.readAllBytes(file);
        } catch (java.io.IOException e) {
            throw bad("Không đọc được ảnh bìa.");
        }
        if (bytes.length > 4_000_000) throw bad("Ảnh bìa quá lớn để AI xem.");
        String mime = url.toLowerCase(Locale.ROOT).endsWith(".png") ? "image/png" : "image/jpeg";
        String prompt = "Ảnh bìa của truyện \"" + story.getTitle() + "\" (" + ("COMIC".equals(story.getType()) ? "truyện tranh" : "truyện chữ") + ").";
        Object json = run(actor, () -> gemini.generateJsonWithImage(COVER, prompt, bytes, mime));
        if (!(json instanceof Map<?, ?> m)) throw aiFailed();
        String verdict = text(m.get("verdict"), 10).toLowerCase(Locale.ROOT);
        if (!Set.of("ok", "review", "reject").contains(verdict)) verdict = "review";
        List<String> issues = new ArrayList<>();
        if (m.get("issues") instanceof List<?> list) {
            for (Object item : list) {
                String s = text(item, 160);
                if (!s.isEmpty() && issues.size() < 6) issues.add(s);
            }
        }
        return new CoverCheck(verdict, text(m.get("summary"), 300), issues);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.service.FileUploadService uploads;

    private static ResponseStatusException aiFailed() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI trả lời sai định dạng, thử lại nhé.");
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
