package com.yomii_app.backend.controller;

import com.yomii_app.backend.community.NoticeService;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.Report;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.ReportRepository;
import com.yomii_app.backend.service.CommentService;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDateTime;
import java.util.Map;

// GM4: admin xem và xử lý báo cáo vi phạm người đọc gửi từ app
@Controller
public class ReportController {
    public static final Map<String, String> REASONS = Map.of(
            "SPAM", "Spam, quảng cáo",
            "OFFENSIVE", "Xúc phạm, thô tục",
            "SPOILER", "Tiết lộ nội dung",
            "COPYRIGHT", "Vi phạm bản quyền",
            "WRONG_INFO", "Sai thông tin",
            "OTHER", "Lý do khác");

    private final ReportRepository reports;
    private final CommentRepository comments;
    private final CommentService commentService;
    private final NoticeService notices;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entities;

    public ReportController(ReportRepository reports, CommentRepository comments, CommentService commentService,
                            NoticeService notices) {
        this.reports = reports;
        this.comments = comments;
        this.commentService = commentService;
        this.notices = notices;
    }

    @GetMapping({"/admin/reports", "/admin/reports.html"})
    public String list(Model model) {
        model.addAttribute("reports", reports.listForAdmin());
        model.addAttribute("pending", reports.countByStatus(Report.PENDING));
        model.addAttribute("reasons", REASONS);
        return "admin/reports/index";
    }

    // Xử lý: với bình luận có thể ẩn luôn bình luận đó. Mọi báo cáo đang chờ về cùng nội dung cũng được đóng.
    @PostMapping("/admin/reports/{id}/resolve")
    @Transactional
    public String resolve(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean hideComment,
                          @RequestParam(required = false) String resolution, java.security.Principal principal,
                          RedirectAttributes redirect) {
        Report report = reports.findById(id).orElse(null);
        if (report == null) {
            redirect.addFlashAttribute("formError", "Không tìm thấy báo cáo.");
            return "redirect:/admin/reports";
        }
        if (!Report.PENDING.equals(report.getStatus())) return "redirect:/admin/reports";
        Comment comment = report.getComment();
        if (hideComment && comment != null && Boolean.TRUE.equals(comment.getStatus())) {
            comment.setStatus(false);
            comments.save(comment);
            commentService.notifyHidden(comment);
        }
        // Cảm nhận vi phạm: xóa phần chữ, giữ số sao; báo cho người viết
        boolean review = report.getReviewId() != null;
        if (hideComment && review) {
            var rating = entities.find(com.yomii_app.backend.entity.Rating.class, report.getReviewId());
            if (rating != null && rating.getReview() != null) {
                rating.setReview(null);
                notices.send(rating.getUser(), Notice.REPORT, "Cảm nhận của bạn đã bị gỡ",
                        "Cảm nhận về truyện \"" + rating.getStory().getTitle() + "\" vi phạm quy định cộng đồng nên đã bị gỡ. Số sao bạn chấm vẫn giữ.",
                        rating.getStory().getId());
            }
        }
        boolean hidden = hideComment && (comment != null || review);
        close(report, Report.RESOLVED, actor(principal), resolution(resolution, hidden
                ? (review ? "Đã gỡ cảm nhận." : "Đã ẩn bình luận.") : null));
        redirect.addFlashAttribute("successMessage", hidden
                ? (review ? "Đã gỡ cảm nhận và đóng báo cáo." : "Đã ẩn bình luận và đóng báo cáo.") : "Đã đánh dấu báo cáo là đã xử lý.");
        return "redirect:/admin/reports";
    }

    @PostMapping("/admin/reports/{id}/dismiss")
    @Transactional
    public String dismiss(@PathVariable Long id, @RequestParam(required = false) String resolution,
                          java.security.Principal principal, RedirectAttributes redirect) {
        Report report = reports.findById(id).orElse(null);
        if (report == null) {
            redirect.addFlashAttribute("formError", "Không tìm thấy báo cáo.");
        } else if (Report.PENDING.equals(report.getStatus())) {
            close(report, Report.DISMISSED, actor(principal), resolution(resolution, null));
            redirect.addFlashAttribute("successMessage", "Đã bỏ qua báo cáo.");
        }
        return "redirect:/admin/reports";
    }

    private static String actor(java.security.Principal principal) {
        return principal == null ? null : principal.getName();
    }

    // Ghi chú kết quả xử lý (GA2); trống thì dùng câu mặc định
    private static String resolution(String note, String fallback) {
        String text = note == null ? "" : note.strip();
        if (text.isEmpty()) return fallback;
        return text.length() > 255 ? text.substring(0, 255) : text;
    }

    private void close(Report report, String status, String actor, String resolution) {
        LocalDateTime now = LocalDateTime.now();
        // Đóng cùng lúc các báo cáo đang chờ về đúng nội dung này
        for (Report same : reports.listForAdmin()) {
            boolean sameTarget = report.getComment() != null
                    ? same.getComment() != null && same.getComment().getId().equals(report.getComment().getId())
                    : report.getReviewId() != null
                    ? report.getReviewId().equals(same.getReviewId())
                    : same.getComment() == null && same.getReviewId() == null && same.getStory().getId().equals(report.getStory().getId());
            if (!sameTarget || !Report.PENDING.equals(same.getStatus())) continue;
            same.setStatus(status);
            same.setHandledAt(now);
            same.setHandledBy(actor);
            same.setResolution(resolution);
            String what = same.getComment() != null ? "bình luận" : same.getReviewId() != null ? "cảm nhận"
                    : "truyện \"" + same.getStory().getTitle() + "\"";
            notices.send(same.getReporter(), Notice.REPORT,
                    Report.RESOLVED.equals(status) ? "Báo cáo của bạn đã được xử lý" : "Báo cáo của bạn đã được xem xét",
                    Report.RESOLVED.equals(status)
                            ? "Cảm ơn bạn đã báo cáo " + what + ". Yomii đã xử lý nội dung này."
                            : "Cảm ơn bạn đã báo cáo " + what + ". Yomii chưa thấy nội dung này vi phạm quy định.",
                    same.getStory().getId());
        }
    }
}
