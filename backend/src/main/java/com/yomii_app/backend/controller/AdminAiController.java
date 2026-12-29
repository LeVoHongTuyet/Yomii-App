package com.yomii_app.backend.controller;

import com.yomii_app.backend.ai.AdminAiService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.time.LocalDate;

// AA2-AA5: nút "AI gợi ý" trên các trang quản trị gọi tới đây (JSON). AI chỉ gợi ý, không tự lưu gì.
// Quyền: /admin/ai/content/** cho biên tập viên, /admin/ai/reports/** cho kiểm duyệt viên, còn lại chỉ admin.
@RestController
public class AdminAiController {
    private final AdminAiService ai;

    public AdminAiController(AdminAiService ai) {
        this.ai = ai;
    }

    public record StoryForm(Long storyId, String title, String authorName, String type, String description) {}
    public record ChapterForm(Long storyId, Long chapterId, Long chapterNumber, String content) {}

    @PostMapping("/admin/ai/content/story")
    public AdminAiService.StorySuggestion story(Principal principal, @RequestBody StoryForm form) {
        return ai.suggestStory(name(principal), form.storyId(), form.title(), form.authorName(), form.type(), form.description());
    }

    @PostMapping("/admin/ai/content/chapter")
    public AdminAiService.ChapterCheck chapter(Principal principal, @RequestBody ChapterForm form) {
        return ai.checkChapter(name(principal), form.storyId(), form.chapterId(), form.chapterNumber(), form.content());
    }

    @PostMapping("/admin/ai/content/cover/{id}")
    public AdminAiService.CoverCheck cover(Principal principal, @PathVariable Long id) {
        return ai.checkCover(name(principal), id);
    }

    @PostMapping("/admin/ai/reports/{id}")
    public AdminAiService.Advice report(Principal principal, @PathVariable Long id) {
        return ai.adviseReport(name(principal), id);
    }

    @PostMapping("/admin/ai/complaints/{id}")
    public AdminAiService.Advice complaint(Principal principal, @PathVariable Long id) {
        return ai.adviseComplaint(name(principal), id);
    }

    @PostMapping("/admin/ai/weekly")
    public AdminAiService.Weekly weekly(Principal principal) {
        return ai.weekly(name(principal), LocalDate.now());
    }

    private static String name(Principal principal) {
        return principal == null ? "?" : principal.getName();
    }
}
