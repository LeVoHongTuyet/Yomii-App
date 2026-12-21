package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.ReadingDtos.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ReadingApiController {
    private final ReadingApiService reading;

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
                             @RequestParam(defaultValue = "") String type,
                             @RequestParam(required = false) Boolean hasChapters,
                             @RequestParam(defaultValue = "") String status,
                             @RequestParam(defaultValue = "new") String sort,
                             @RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "20") int size) {
        return reading.stories(keyword, category, type, hasChapters, status, sort, page, size);
    }

    @GetMapping("/stories/updates")
    public UpdatePage updates(@RequestParam(defaultValue = "") String type,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size) {
        return reading.updates(type, page, size);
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
    public List<ReadingApiService.ReaderComment> comments(@PathVariable Long id) {
        return reading.recentComments(id);
    }

    @GetMapping("/stories/{id}/chapters")
    public List<ChapterItem> chapters(@PathVariable Long id) {
        return reading.chapters(id);
    }

    @GetMapping("/chapters/{id}")
    public ChapterContent chapter(@PathVariable Long id) {
        return reading.read(id);
    }
}
