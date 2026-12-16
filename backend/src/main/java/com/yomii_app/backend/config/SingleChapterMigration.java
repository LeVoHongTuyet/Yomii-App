package com.yomii_app.backend.config;

import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.service.StoryService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Truyện 1 tập tạo trước đây lưu nội dung ngay trên truyện: chuyển sang chương để đọc
@Component
public class SingleChapterMigration implements ApplicationRunner {
    private final StoryRepository stories;
    private final ChapterRepository chapters;
    private final StoryService storyService;

    public SingleChapterMigration(StoryRepository stories, ChapterRepository chapters, StoryService storyService) {
        this.stories = stories;
        this.chapters = chapters;
        this.storyService = storyService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (var story : stories.findByHasChaptersFalse()) {
            if (!chapters.existsByStory_Id(story.getId())) {
                storyService.createSingleChapter(story, story.getContent());
                story.setContent(null);
            }
        }
    }
}
