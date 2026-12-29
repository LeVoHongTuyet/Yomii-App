package com.yomii_app.backend.writer;

import com.yomii_app.backend.ai.AdminAiService;
import com.yomii_app.backend.api.ReadingApiController;
import com.yomii_app.backend.api.ReadingApiService;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.writer.WriterService.*;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

// API cho người đọc tự đăng truyện chữ
@RestController
@RequestMapping("/api/v1/writer")
public class WriterController {
    public record RegisterForm(String penName, Boolean agreed) {}
    public record CheckForm(String content) {}
    public record SuggestForm(String title, String description) {}

    private final WriterService writers;
    private final ReadingApiService reading;
    private final AdminAiService ai;
    private final EntityManager entities;

    public WriterController(WriterService writers, ReadingApiService reading, AdminAiService ai, EntityManager entities) {
        this.writers = writers;
        this.reading = reading;
        this.ai = ai;
        this.entities = entities;
    }

    @GetMapping("/me")
    public Profile me(Authentication auth) {
        return writers.profile(user(auth));
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.service.EmailVerifyService emailVerify;

    @PostMapping("/register")
    @Transactional
    public Profile register(Authentication auth, @RequestBody(required = false) RegisterForm form) {
        emailVerify.require(user(auth));
        return writers.register(user(auth), form == null ? null : form.penName(), form != null && Boolean.TRUE.equals(form.agreed()));
    }

    @GetMapping("/stories")
    public List<StoryRow> stories(Authentication auth) {
        return writers.stories(user(auth)).stream().map(this::abs).toList();
    }

    @PostMapping("/stories")
    public StoryRow createStory(Authentication auth, @RequestBody(required = false) StoryForm form) {
        return abs(writers.createStory(user(auth), form));
    }

    @GetMapping("/stories/{id}")
    public StoryRow story(Authentication auth, @PathVariable Long id) {
        return abs(writers.story(user(auth), id));
    }

    @PutMapping("/stories/{id}")
    public StoryRow updateStory(Authentication auth, @PathVariable Long id, @RequestBody(required = false) StoryForm form) {
        return abs(writers.updateStory(user(auth), id, form));
    }

    @PostMapping("/stories/{id}/cover")
    public StoryRow cover(Authentication auth, @PathVariable Long id, @RequestParam(value = "image", required = false) MultipartFile image) {
        return abs(writers.cover(user(auth), id, image));
    }

    @PostMapping("/stories/{id}/submit")
    public StoryRow submitStory(Authentication auth, @PathVariable Long id) {
        return abs(writers.submitStory(user(auth), id));
    }

    @DeleteMapping("/stories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteStory(Authentication auth, @PathVariable Long id) {
        writers.deleteStory(user(auth), id);
    }

    @GetMapping("/stories/{id}/chapters")
    public List<ChapterRow> chapters(Authentication auth, @PathVariable Long id) {
        return writers.chapterRows(user(auth), id);
    }

    @PostMapping("/stories/{id}/chapters")
    public ChapterDetail createChapter(Authentication auth, @PathVariable Long id, @RequestBody(required = false) ChapterForm form) {
        return abs(writers.createChapter(user(auth), id, form));
    }

    @GetMapping("/chapters/{id}")
    public ChapterDetail chapter(Authentication auth, @PathVariable Long id) {
        return abs(writers.chapter(user(auth), id));
    }

    @PutMapping("/chapters/{id}")
    public ChapterDetail updateChapter(Authentication auth, @PathVariable Long id, @RequestBody(required = false) ChapterForm form) {
        return abs(writers.updateChapter(user(auth), id, form));
    }

    // Hẹn giờ đăng: publishAt dạng 2026-12-30T20:00 (giờ máy chủ); null hoặc bỏ trống để bỏ hẹn
    public record ScheduleForm(String publishAt) {}

    @PutMapping("/chapters/{id}/schedule")
    public ChapterDetail schedule(Authentication auth, @PathVariable Long id, @RequestBody(required = false) ScheduleForm form) {
        java.time.LocalDateTime at = null;
        String raw = form == null ? null : form.publishAt();
        if (raw != null && !raw.isBlank()) {
            try {
                at = java.time.LocalDateTime.parse(raw.strip().length() > 19 ? raw.strip().substring(0, 19) : raw.strip());
            } catch (java.time.format.DateTimeParseException e) {
                throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Giờ đăng không hợp lệ.");
            }
        }
        return abs(writers.schedule(user(auth), id, at));
    }

    // Xu tác giả đã nhận từ người đọc
    @GetMapping("/earnings")
    public com.yomii_app.backend.payment.WriterShareService.Earnings earnings(Authentication auth) {
        return shares.earnings(writers.writer(user(auth)).getId());
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.payment.WriterShareService shares;

    @GetMapping("/stories/{id}/stats")
    public java.util.List<com.yomii_app.backend.writer.WriterService.ChapterStat> stats(Authentication auth, @PathVariable Long id) {
        return writers.chapterStats(user(auth), id);
    }

    @PostMapping("/chapters/{id}/submit")
    public ChapterDetail submitChapter(Authentication auth, @PathVariable Long id) {
        return abs(writers.submitChapter(user(auth), id));
    }

    @DeleteMapping("/chapters/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteChapter(Authentication auth, @PathVariable Long id) {
        writers.deleteChapter(user(auth), id);
    }

    // AI kiểm tra chương (dùng chung AA3), chỉ trên chương của chính mình
    @PostMapping("/chapters/{id}/check")
    @Transactional(readOnly = true)
    public AdminAiService.ChapterCheck check(Authentication auth, @PathVariable Long id, @RequestBody(required = false) CheckForm form) {
        User user = writers.writer(user(auth));
        var chapter = writers.ownChapter(user, id);
        if ("COMIC".equals(chapter.getStory().getType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "AI kiểm tra chỉ dùng cho truyện chữ.");
        }
        String content = form != null && form.content() != null ? form.content() : chapter.getContent();
        return ai.checkChapter("writer:" + user.getId(), chapter.getStory().getId(), chapter.getId(), chapter.getChapterNumber(), content);
    }

    // AI gợi ý mô tả và thể loại (dùng chung AA2) từ các chương đã viết
    @PostMapping("/stories/{id}/suggest")
    @Transactional(readOnly = true)
    public AdminAiService.StorySuggestion suggest(Authentication auth, @PathVariable Long id, @RequestBody(required = false) SuggestForm form) {
        User user = writers.writer(user(auth));
        var story = writers.own(user, id);
        String title = form != null && form.title() != null && !form.title().isBlank() ? form.title() : story.getTitle();
        String current = form != null && form.description() != null ? form.description() : story.getDescription();
        return ai.suggestStory("writer:" + user.getId(), story.getId(), title, user.getPenName(), story.getType(), current);
    }

    // Truyện tranh: tải thêm trang ảnh (trường "images", nhiều file), xóa và đổi thứ tự trang
    @PostMapping(value = "/chapters/{id}/pages", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public ChapterDetail addPages(Authentication auth, @PathVariable Long id,
                                  @RequestParam(value = "images", required = false) List<MultipartFile> images) {
        return abs(writers.addPages(user(auth), id, images));
    }

    @DeleteMapping("/pages/{id}")
    public ChapterDetail deletePage(Authentication auth, @PathVariable Long id) {
        return abs(writers.deletePage(user(auth), id));
    }

    @PostMapping("/pages/{id}/move")
    public ChapterDetail movePage(Authentication auth, @PathVariable Long id, @RequestParam(defaultValue = "up") String direction) {
        return abs(writers.movePage(user(auth), id, direction));
    }

    private ChapterDetail abs(ChapterDetail d) {
        return new ChapterDetail(d.id(), d.storyId(), d.storyTitle(), d.number(), d.title(), d.content(), d.review(), d.reviewNote(),
                d.published(), d.publishAt(), d.scheduled(), d.type(),
                d.pages().stream().map(p -> new com.yomii_app.backend.writer.WriterService.PageItem(p.id(), p.number(),
                        reading.absoluteUrl(p.image()))).toList());
    }

    private StoryRow abs(StoryRow r) {
        return new StoryRow(r.id(), r.type(), r.title(), r.description(), reading.absoluteUrl(r.coverImage()), r.status(), r.review(),
                r.reviewNote(), r.published(), r.views(), r.chapters(), r.pendingChapters(), r.categories(), r.updatedAt());
    }

    private User user(Authentication auth) {
        String viewer = ReadingApiController.viewer(auth);
        User user = viewer == null ? null : entities.find(User.class, viewer);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập.");
        }
        return user;
    }
}
