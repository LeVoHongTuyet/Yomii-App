package com.yomii_app.backend.audit;

import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.AuditLogRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.util.Map;

// Nhật ký thao tác (GA6): mọi lệnh POST thành công trong /admin được ghi lại: ai, làm gì, với cái gì.
// Tên đối tượng lấy trước khi lệnh chạy để xóa hẳn vẫn còn tên trong nhật ký.
@Component
public class AdminAuditInterceptor implements HandlerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(AdminAuditInterceptor.class);
    private static final String PENDING = AdminAuditInterceptor.class.getName() + ".pending";

    static final Map<String, String> TARGETS = Map.ofEntries(
            Map.entry("stories", "Truyện"), Map.entry("chapters", "Chương"), Map.entry("pages", "Trang truyện"),
            Map.entry("categories", "Thể loại"), Map.entry("users", "Người dùng"), Map.entry("comments", "Bình luận"),
            Map.entry("reports", "Báo cáo"), Map.entry("favorites", "Yêu thích"),
            Map.entry("reading-histories", "Lịch sử đọc"), Map.entry("banners", "Banner"),
            Map.entry("announcements", "Thông báo"), Map.entry("coin-packs", "Gói xu"),
            Map.entry("transactions", "Giao dịch xu"), Map.entry("coin-settings", "Cài đặt xu"),
            Map.entry("gift-codes", "Mã quà tặng"), Map.entry("banned-words", "Từ cấm"),
            Map.entry("complaints", "Khiếu nại"), Map.entry("coin-events", "Sự kiện xu"),
            Map.entry("writers", "Tác giả"), Map.entry("contests", "Cuộc thi viết"));

    static final Map<String, String> ACTIONS = Map.ofEntries(
            Map.entry("update", "Sửa"), Map.entry("delete", "Chuyển vào thùng rác"), Map.entry("force", "Xóa hẳn"),
            Map.entry("restore", "Khôi phục"), Map.entry("lock", "Khóa"), Map.entry("unlock", "Mở khóa"),
            Map.entry("role", "Đổi vai trò"), Map.entry("resolve", "Xử lý"), Map.entry("dismiss", "Bỏ qua"),
            Map.entry("move", "Đổi thứ tự"), Map.entry("adjust", "Cộng/trừ xu"), Map.entry("toggle", "Bật/tắt"),
            Map.entry("reject", "Từ chối"), Map.entry("stop", "Kết thúc/hủy"), Map.entry("announce", "Công bố kết quả"));

    private final AuditLogRepository logs;
    private final EntityManager entities;

    public AdminAuditInterceptor(AuditLogRepository logs, EntityManager entities) {
        this.logs = logs;
        this.entities = entities;
    }

    private record Pending(String action, String type, String id, String label) {}

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) return true;
        String path = request.getRequestURI().substring(request.getContextPath().length());
        String[] parts = path.replaceFirst("^/", "").split("/");
        if (parts.length < 2 || !"admin".equals(parts[0]) || !TARGETS.containsKey(parts[1])) return true;
        String resource = parts[1];
        // Thử phân loại một câu bằng AI: không thay đổi gì, không ghi nhật ký
        if ("banned-words".equals(resource) && parts.length >= 3 && "ai-test".equals(parts[2])) return true;
        String id = parts.length >= 3 ? parts[2] : null;
        String verb = parts.length >= 4 ? parts[3] : null;
        String action = verb == null ? ("announcements".equals(resource) ? "Gửi" : "coin-settings".equals(resource) ? "Sửa" : "Thêm")
                : ACTIONS.getOrDefault(verb, verb);
        if ("resolve".equals(verb) && "true".equals(request.getParameter("hideComment"))) action = "Ẩn bình luận và xử lý";
        String label;
        try {
            label = id == null ? newLabel(request) : label(resource, id);
        } catch (RuntimeException e) {
            label = null;
        }
        if ("banned-words".equals(resource) && "delete".equals(verb)) action = "Bỏ từ cấm";
        if ("complaints".equals(resource) && "resolve".equals(verb)) action = "Duyệt, cộng xu";
        if ("complaints".equals(resource) && ("resolve".equals(verb) || "reject".equals(verb))) {
            label = suffix(label, "— " + request.getParameter("reason"));
        }
        if ("role".equals(verb)) label = suffix(label, "→ " + request.getParameter("role"));
        if ("banned-words".equals(resource) && "ai".equals(id)) {
            action = "Bật/tắt";
            id = null;
            label = "Kiểm duyệt bằng AI: " + ("true".equals(request.getParameter("on")) ? "bật" : "tắt");
        }
        // /admin/transactions/adjust: phần thứ 3 là thao tác chứ không phải id
        if ("transactions".equals(resource) && "adjust".equals(id)) {
            action = ACTIONS.get("adjust");
            id = null;
            label = request.getParameter("username") + " " + request.getParameter("coins") + " xu: " + request.getParameter("reason");
        }
        // GA22: /admin/chapters/schedule là thao tác hàng loạt, không phải id chương
        if ("chapters".equals(resource) && "schedule".equals(id)) {
            action = "Lên lịch hàng loạt";
            id = null;
            String[] ids = request.getParameterValues("chapterIds");
            label = (ids == null ? 0 : ids.length) + " chương";
        }
        // /admin/writers/stories|chapters/{id}/approve|reject và /admin/writers/{userId}/ban
        if ("writers".equals(resource)) {
            boolean chapter = "chapters".equals(id);
            if ((chapter || "stories".equals(id)) && parts.length >= 5) {
                String target = parts[3];
                action = "approve".equals(parts[4]) ? "Duyệt" : "Trả lại";
                label = writerLabel(chapter, target);
                if ("reject".equals(parts[4])) label = suffix(label, "— " + request.getParameter("note"));
                request.setAttribute(PENDING, new Pending(action, chapter ? "Chương" : "Truyện", target, label));
                return true;
            }
            if ("ban".equals(verb)) {
                var user = entities.find(com.yomii_app.backend.entity.User.class, id);
                action = "true".equals(request.getParameter("on")) ? "Khóa quyền tác giả" : "Mở lại quyền tác giả";
                label = user == null ? null : user.getPenName() + " (@" + user.getUsername() + ")";
            }
        }
        if ("lock".equals(verb)) label = suffix(label, "forever".equals(request.getParameter("duration"))
                ? "vĩnh viễn" : request.getParameter("duration") + " ngày");
        request.setAttribute(PENDING, new Pending(action, TARGETS.get(resource), id, label));
        return true;
    }

    // Thành công = trả về chuyển trang và không kèm lỗi; trả lại form để sửa lỗi thì không ghi
    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView view) {
        if (!(request.getAttribute(PENDING) instanceof Pending pending)) return;
        String name = view == null ? null : view.getViewName();
        if (name == null || !name.startsWith("redirect:")) return;
        if (RequestContextUtils.getOutputFlashMap(request).containsKey("formError")) return;
        String actor = request.getUserPrincipal() == null ? "?" : request.getUserPrincipal().getName();
        try {
            logs.save(AuditLog.of(actor, pending.action(), pending.type(), pending.id(), pending.label()));
        } catch (RuntimeException e) {
            log.warn("Không ghi được nhật ký thao tác: {}", e.getMessage());
        }
    }

    private static String suffix(String label, String extra) {
        return label == null ? extra : label + " " + extra;
    }

    private String newLabel(HttpServletRequest request) {
        for (String field : new String[]{"title", "name", "username", "code", "word"}) {
            String value = request.getParameter(field);
            if (value != null && !value.isBlank()) return value.strip();
        }
        // Banner mới, thông báo gửi cho người theo dõi một truyện
        String storyId = request.getParameter("storyId");
        if (storyId != null && !storyId.isBlank()) {
            Story story = entities.find(Story.class, Long.valueOf(storyId));
            if (story != null) return story.getTitle();
        }
        return null;
    }

    private String label(String resource, String id) {
        return switch (resource) {
            case "users" -> {
                User user = entities.find(User.class, id);
                yield user == null ? null : user.getUsername();
            }
            case "stories" -> {
                Story story = entities.find(Story.class, Long.valueOf(id));
                yield story == null ? null : story.getTitle();
            }
            case "chapters" -> {
                Chapter chapter = entities.find(Chapter.class, Long.valueOf(id));
                yield chapter == null ? null : (chapter.getStory() == null ? "" : chapter.getStory().getTitle() + " · ")
                        + "Chương " + chapter.getChapterNumber();
            }
            case "pages" -> {
                ChapterPage page = entities.find(ChapterPage.class, Long.valueOf(id));
                yield page == null || page.getChapter() == null ? null
                        : page.getChapter().getStory().getTitle() + " · Chương " + page.getChapter().getChapterNumber()
                        + " · Trang " + page.getPageNumber();
            }
            case "categories" -> {
                Category category = entities.find(Category.class, Long.valueOf(id));
                yield category == null ? null : category.getName();
            }
            case "comments" -> {
                Comment comment = entities.find(Comment.class, Long.valueOf(id));
                yield comment == null ? null : comment.getUser().getUsername() + ": " + shorten(comment.getContent());
            }
            case "reports" -> {
                Report report = entities.find(Report.class, Long.valueOf(id));
                yield report == null ? null : (report.getComment() != null ? "Bình luận ở " : "Truyện ")
                        + report.getStory().getTitle();
            }
            case "banners" -> {
                Banner banner = entities.find(Banner.class, Long.valueOf(id));
                yield banner == null ? null : banner.getStory().getTitle();
            }
            case "coin-packs" -> {
                CoinPack pack = entities.find(CoinPack.class, Long.valueOf(id));
                yield pack == null ? null : pack.getName();
            }
            case "complaints" -> {
                var c = entities.find(com.yomii_app.backend.entity.TopupComplaint.class, Long.valueOf(id));
                yield c == null ? null : c.getUsername() + " · " + c.getTransaction().getTxnRef();
            }
            case "banned-words" -> {
                var word = entities.find(com.yomii_app.backend.entity.BannedWord.class, Long.valueOf(id));
                yield word == null ? null : word.getWord();
            }
            case "coin-events" -> {
                var event = entities.find(com.yomii_app.backend.entity.CoinEvent.class, Long.valueOf(id));
                yield event == null ? null : event.getName();
            }
            case "contests" -> {
                var contest = entities.find(com.yomii_app.backend.entity.Contest.class, Long.valueOf(id));
                yield contest == null ? null : contest.getTitle();
            }
            case "gift-codes" -> {
                var gift = entities.find(com.yomii_app.backend.entity.GiftCode.class, Long.valueOf(id));
                yield gift == null ? null : gift.getCode();
            }
            default -> null;
        };
    }

    private String writerLabel(boolean chapter, String id) {
        try {
            if (chapter) {
                var c = entities.find(com.yomii_app.backend.entity.Chapter.class, Long.valueOf(id));
                return c == null ? null : c.getStory().getTitle() + " · chương " + c.getChapterNumber();
            }
            var s = entities.find(com.yomii_app.backend.entity.Story.class, Long.valueOf(id));
            return s == null ? null : s.getTitle();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String shorten(String text) {
        if (text == null) return "";
        String flat = text.strip().replaceAll("\\s+", " ");
        return flat.length() <= 60 ? flat : flat.substring(0, 59) + "…";
    }
}
