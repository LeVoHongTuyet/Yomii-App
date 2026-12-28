package com.yomii_app.backend.controller;

import com.yomii_app.backend.repository.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {
    private final StoryRepository stories;
    private final ChapterRepository chapters;
    private final UserRepository users;
    private final CategoryRepository categories;
    private final CommentRepository comments;
    private final FavoriteRepository favorites;
    private final ReadingHistoryRepository readingHistories;
    private final com.yomii_app.backend.payment.AlertService alerts;

    public DashboardController(StoryRepository stories, ChapterRepository chapters,
                               UserRepository users, CategoryRepository categories,
                               CommentRepository comments, FavoriteRepository favorites,
                               ReadingHistoryRepository readingHistories,
                               com.yomii_app.backend.payment.AlertService alerts) {
        this.alerts = alerts;
        this.stories = stories;
        this.chapters = chapters;
        this.users = users;
        this.categories = categories;
        this.comments = comments;
        this.favorites = favorites;
        this.readingHistories = readingHistories;
    }

    @GetMapping({"/admin", "/admin/", "/admin/dashboard", "/admin/dashboard.html"})
    public String getDashboardPage(Model model, org.springframework.security.core.Authentication authentication) {
        // GA21: cảnh báo tiền xu chỉ admin thấy (biên tập viên, kiểm duyệt viên không vào được trang thanh toán)
        boolean admin = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        model.addAttribute("alerts", admin ? alerts.alerts(java.time.LocalDateTime.now()) : java.util.List.of());
        // Số liệu chính
        model.addAttribute("storyCount", stories.countByDeletedAtIsNull());
        model.addAttribute("chapterCount", chapters.countByDeletedAtIsNullAndStory_DeletedAtIsNull());
        model.addAttribute("userCount", users.countByDeletedAtIsNull());
        model.addAttribute("viewCount", stories.sumViewCount());
        // Hoạt động của người đọc
        model.addAttribute("commentCount", comments.countByDeletedAtIsNull());
        model.addAttribute("favoriteCount", favorites.countByDeletedAtIsNull());
        model.addAttribute("readingCount", readingHistories.countByDeletedAtIsNull());
        model.addAttribute("categoryCount", categories.countByDeletedAtIsNull());
        // Danh sách truyện
        model.addAttribute("recentStories", stories.findTop5ByDeletedAtIsNullOrderByCreateAtDescIdDesc());
        model.addAttribute("topStories", stories.findTop5ByDeletedAtIsNullOrderByViewCountDescIdDesc());
        return "admin/dashboard";
    }

    // Vào trang không thuộc vai trò của mình (GA7)
    @org.springframework.web.bind.annotation.RequestMapping("/admin/denied")
    public String denied(jakarta.servlet.http.HttpServletResponse response) {
        response.setStatus(403);
        return "admin/denied";
    }
}
