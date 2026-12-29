package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.ReadingDtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ReadingApiController {
    private final ReadingApiService reading;

    @org.springframework.beans.factory.annotation.Autowired
    private RecommendationService recommendations;

    // Gợi ý theo thói quen đọc; chưa đăng nhập thì là truyện thịnh hành
    @GetMapping("/recommendations")
    public List<RecommendationService.Recommendation> recommendations(org.springframework.security.core.Authentication auth,
                                                                    @RequestParam(defaultValue = "12") int size) {
        return recommendations.forUser(viewer(auth), size);
    }

    public ReadingApiController(ReadingApiService reading) {
        this.reading = reading;
    }

    @GetMapping("/categories")
    public List<CategoryItem> categories() {
        return reading.categories();
    }

    @GetMapping("/stories")
    public StoryPage stories(@RequestParam(defaultValue = "") String keyword,
                             @RequestParam(required = false) Long category,
                             @RequestParam(required = false) List<Long> categories,
                             @RequestParam(required = false) Integer minChapters,
                             @RequestParam(required = false) Integer maxChapters,
                             @RequestParam(defaultValue = "") String type,
                             @RequestParam(required = false) Boolean hasChapters,
                             @RequestParam(defaultValue = "") String status,
                             @RequestParam(defaultValue = "new") String sort,
                             @RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "20") int size,
                             @RequestParam(required = false) String snapshot) {
        var ids = new java.util.ArrayList<Long>();
        if (category != null) ids.add(category);
        if (categories != null) ids.addAll(categories);
        return reading.stories(keyword, ids, minChapters, maxChapters, type, hasChapters, status, sort, page, size, snapshot);
    }

    @GetMapping("/stories/updates")
    public UpdatePage updates(@RequestParam(defaultValue = "") String type,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size,
                              @RequestParam(required = false) String snapshot) {
        return reading.updates(type, page, size, snapshot);
    }

    @GetMapping("/stories/library")
    public List<ReadingApiService.LibraryBook> library(@RequestParam List<Long> ids) {
        return reading.library(ids);
    }

    @GetMapping("/stories/{id}")
    public StoryDetail story(@PathVariable Long id) {
        return reading.story(id);
    }

    @GetMapping("/stories/{id}/comments")
    public List<ReadingApiService.ReaderComment> comments(@PathVariable Long id,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "5") int size,
                                                          org.springframework.security.core.Authentication authentication) {
        String viewer = authentication == null
                || authentication instanceof org.springframework.security.authentication.AnonymousAuthenticationToken
                ? null : authentication.getName();
        return reading.recentComments(id, page, size, viewer);
    }

    @GetMapping("/stories/{id}/chapters")
    public List<ChapterItem> chapters(@PathVariable Long id, org.springframework.security.core.Authentication authentication) {
        return reading.chapters(id, viewer(authentication));
    }

    @GetMapping("/chapters/{id}")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public ChapterContent chapter(@PathVariable Long id, org.springframework.security.core.Authentication authentication) {
        return reading.read(id, viewer(authentication));
    }

    public static String viewer(org.springframework.security.core.Authentication authentication) {
        return authentication == null
                || authentication instanceof org.springframework.security.authentication.AnonymousAuthenticationToken
                ? null : authentication.getName();
    }

    @PostMapping("/chapters/{id}/view")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recordView(@PathVariable Long id, Principal reader) {
        reading.recordView(id, reader.getName());
    }
}
