package com.yomii_app.backend.controller;

import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.writer.WriterService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.function.Supplier;

// Duyệt truyện và chương do người đọc (tác giả) tự đăng; khóa quyền tác giả
@Controller
@RequestMapping("/admin/writers")
public class WriterReviewController {
    private final WriterService writers;

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.writer.PlagiarismService plagiarism;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entities;

    public WriterReviewController(WriterService writers) {
        this.writers = writers;
    }

    @GetMapping
    public String index(@RequestParam(defaultValue = "pending") String tab, Model model) {
        if (!List.of("pending", "writers").contains(tab)) tab = "pending";
        List<Story> stories = writers.pendingStories();
        List<Chapter> chapters = writers.pendingChapters();
        model.addAttribute("tab", tab);
        model.addAttribute("stories", stories);
        model.addAttribute("chapters", chapters);
        model.addAttribute("pendingCount", stories.size() + chapters.size());
        if ("writers".equals(tab)) {
            model.addAttribute("writers", writers.writers());
            model.addAttribute("storyCounts", writers.storyCounts());
        }
        return "admin/writers/index";
    }

    @GetMapping("/stories/{id}")
    public String story(@PathVariable Long id, Model model) {
        Story story = writers.reviewStory(id);
        List<Chapter> chapters = writers.reviewChapters(story);
        model.addAttribute("story", story);
        model.addAttribute("chapters", chapters);
        model.addAttribute("flagged", writers.hasBannedWords(story.getTitle()) || writers.hasBannedWords(story.getDescription())
                || chapters.stream().anyMatch(c -> writers.hasBannedWords(c.getContent())));
        return "admin/writers/story";
    }

    @GetMapping("/chapters/{id}")
    public String chapter(@PathVariable Long id, Model model) {
        Chapter chapter = writers.reviewChapter(id);
        model.addAttribute("chapter", chapter);
        model.addAttribute("story", chapter.getStory());
        // Truyện tranh: các trang ảnh của chương để xem trước khi duyệt
        model.addAttribute("pages", entities.createQuery("""
                        select p from ChapterPage p where p.chapter.id = :c and p.deletedAt is null order by p.pageNumber, p.id""",
                        com.yomii_app.backend.entity.ChapterPage.class).setParameter("c", id).getResultList());
        // Truyện chữ: tìm câu trùng nguyên văn với chương của truyện khác
        if (!"COMIC".equals(chapter.getStory().getType())) model.addAttribute("copy", plagiarism.check(chapter));
        model.addAttribute("flagged", writers.hasBannedWords(chapter.getContent()) || writers.hasBannedWords(chapter.getTitle()));
        return "admin/writers/chapter";
    }

    @PostMapping("/stories/{id}/approve")
    public String approveStory(@PathVariable Long id, RedirectAttributes redirect) {
        return act(redirect, () -> "Đã duyệt truyện \"" + writers.approveStory(id) + "\".");
    }

    @PostMapping("/stories/{id}/reject")
    public String rejectStory(@PathVariable Long id, @RequestParam(required = false) String note, RedirectAttributes redirect) {
        return act(redirect, () -> "Đã trả lại truyện \"" + writers.rejectStory(id, note) + "\" cho tác giả.");
    }

    @PostMapping("/chapters/{id}/approve")
    public String approveChapter(@PathVariable Long id, RedirectAttributes redirect) {
        return act(redirect, () -> "Đã duyệt " + writers.approveChapter(id) + ".");
    }

    @PostMapping("/chapters/{id}/reject")
    public String rejectChapter(@PathVariable Long id, @RequestParam(required = false) String note, RedirectAttributes redirect) {
        return act(redirect, () -> "Đã trả lại " + writers.rejectChapter(id, note) + " cho tác giả.");
    }

    @PostMapping("/{userId}/ban")
    public String ban(@PathVariable String userId, @RequestParam boolean on, RedirectAttributes redirect) {
        try {
            String name = writers.ban(userId, on);
            redirect.addFlashAttribute("successMessage", (on ? "Đã khóa" : "Đã mở lại") + " quyền tác giả của " + name + ".");
        } catch (ResponseStatusException e) {
            redirect.addFlashAttribute("formError", e.getReason());
        }
        return "redirect:/admin/writers?tab=writers";
    }

    private String act(RedirectAttributes redirect, Supplier<String> work) {
        try {
            redirect.addFlashAttribute("successMessage", work.get());
        } catch (ResponseStatusException e) {
            redirect.addFlashAttribute("formError", e.getReason());
        }
        return "redirect:/admin/writers";
    }
}
