package com.yomii_app.backend.ai;

import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.payment.CoinSettings;
import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// AA1: kiểm duyệt bình luận bằng AI. Từ cấm (GA14) vẫn là lớp chặn đầu; bình luận lọt qua
// được hiện ngay, AI xem sau ở luồng nền. Xúc phạm, spam hay tiết lộ nội dung thì tự ẩn
// và đưa vào hàng chờ duyệt (flagged) kèm lý do.
@Service
public class AiCommentModerator {
    private static final Logger log = LoggerFactory.getLogger(AiCommentModerator.class);

    private static final String SYSTEM = """
            Bạn kiểm duyệt bình luận trong ứng dụng đọc truyện tiếng Việt. Phân loại bình luận thành một nhãn:
            OK: bình thường, kể cả chê truyện lịch sự, góp ý, hỏi đáp, cảm xúc.
            TOXIC: xúc phạm, chửi bới, miệt thị, quấy rối người khác (kể cả viết lách, viết tắt, chèn ký tự để né lọc).
            SPAM: quảng cáo, link rác, kêu gọi sang app/web khác, lặp vô nghĩa.
            SPOILER: tiết lộ rõ diễn biến quan trọng chưa xảy ra (ai chết, kết truyện, danh tính bí mật...).
            Nếu không chắc thì chọn OK. Trả về JSON đúng dạng {"verdict":"OK|TOXIC|SPAM|SPOILER","reason":"lý do ngắn tiếng Việt"}.""";

    private static final Pattern VERDICT = Pattern.compile("\"verdict\"\\s*:\\s*\"(\\w+)\"");
    private static final Pattern REASON = Pattern.compile("\"reason\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    static final Map<String, String> LABELS = Map.of(
            "TOXIC", "xúc phạm", "SPAM", "spam", "SPOILER", "tiết lộ nội dung");

    public record Verdict(String label, String reason) {
        public boolean hide() { return LABELS.containsKey(label); }
    }

    private final GeminiClient gemini;
    private final CoinSettings settings;
    private final EntityManager entities;
    private final TransactionTemplate tx;
    private final ExecutorService worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(500), r -> {
                Thread t = new Thread(r, "ai-moderation");
                t.setDaemon(true);
                return t;
            });

    public AiCommentModerator(GeminiClient gemini, CoinSettings settings, EntityManager entities,
                              PlatformTransactionManager transactions) {
        this.gemini = gemini;
        this.settings = settings;
        this.entities = entities;
        this.tx = new TransactionTemplate(transactions);
    }

    public boolean enabled() {
        return gemini.enabled() && settings.aiModeration();
    }

    // Gọi trong giao dịch lưu bình luận: chỉ xem sau khi giao dịch đã ghi xong
    public void reviewLater(Long commentId) {
        if (!enabled()) return;
        Runnable job = () -> {
            try {
                worker.execute(() -> review(commentId));
            } catch (RejectedExecutionException e) {
                log.warn("Hàng chờ kiểm duyệt AI đầy, bỏ qua bình luận {}", commentId);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() { job.run(); }
            });
        } else {
            job.run();
        }
    }

    public void review(Long commentId) {
        try {
            String text = tx.execute(s -> {
                Comment c = entities.find(Comment.class, commentId);
                if (c == null || c.getDeletedAt() != null || !Boolean.TRUE.equals(c.getStatus())) return null;
                return "Truyện: " + c.getStory().getTitle() + "\nBình luận: " + c.getContent();
            });
            if (text == null) return;
            Verdict verdict = classify(text);
            if (!verdict.hide()) return;
            tx.executeWithoutResult(s -> {
                Comment c = entities.find(Comment.class, commentId);
                // Kiểm duyệt viên đã xử lý trong lúc chờ thì thôi
                if (c == null || c.getDeletedAt() != null || !Boolean.TRUE.equals(c.getStatus())) return;
                c.setStatus(false);
                c.setFlagged(true);
                c.setModerationNote(note(verdict));
            });
        } catch (RuntimeException e) {
            // Lỗi AI thì giữ nguyên bình luận, không chặn người đọc
            log.warn("Không kiểm duyệt AI được bình luận {}: {}", commentId, e.getMessage());
        }
    }

    public Verdict classify(String text) {
        return parse(gemini.generate(SYSTEM, text, true));
    }

    public static Verdict parse(String json) {
        Matcher v = VERDICT.matcher(json == null ? "" : json);
        String label = v.find() ? v.group(1).toUpperCase(Locale.ROOT) : "OK";
        Matcher r = REASON.matcher(json == null ? "" : json);
        String reason = r.find() ? r.group(1).replace("\\\"", "\"").replace("\\n", " ").strip() : "";
        return new Verdict(label, reason);
    }

    static String note(Verdict verdict) {
        String text = "AI: " + LABELS.get(verdict.label()) + (verdict.reason().isEmpty() ? "" : " - " + verdict.reason());
        return text.length() > 255 ? text.substring(0, 254) + "…" : text;
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }
}
