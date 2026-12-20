package com.yomii_app.backend;

import com.yomii_app.backend.dto.request.ChapterUpdateRequest;
import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.*;
import com.yomii_app.backend.service.ChapterService;
import com.yomii_app.backend.service.StoryService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:chapter_move_history;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class ChapterMoveHistoryTests {
    @Autowired ChapterService chapterService;
    @Autowired StoryService storyService;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired ReadingHistoryRepository histories;
    @Autowired UserRepository users;
    @Autowired EntityManager em;
    Story source;
    Story target;
    Chapter moved;
    ReadingHistory active;
    ReadingHistory trashed;
    ReadingHistory unrelated;
    String userId;
    final LocalDateTime deletedAt = LocalDateTime.of(2020, 1, 1, 0, 0);

    @BeforeEach void setUp() {
        source = story("A");
        target = story("B");
        moved = chapter(source, 1L);
        User user = new User();
        user.setUsername("chapter-move-reader");
        userId = users.saveAndFlush(user).getId();
        active = history(moved, user, null);
        trashed = history(moved, user, deletedAt);
        unrelated = history(chapter(source, 2L), user, null);
        reload();
    }

    @Test void moveUpdatesActiveAndTrashedHistoryWithoutChangingProgress() {
        chapterService.updateChapter(moved.getId(), moveRequest());
        reload();
        assertEquals(target.getId(), chapters.findById(moved.getId()).orElseThrow().getStory().getId());
        for (Long id : new Long[]{active.getId(), trashed.getId()}) {
            ReadingHistory saved = histories.findById(id).orElseThrow();
            assertEquals(target.getId(), saved.getStory().getId());
            assertEquals(moved.getId(), saved.getChapter().getId());
            assertEquals(userId, saved.getUser().getId());
            assertEquals(7, saved.getPageNumber());
        }
        assertNull(histories.findById(active.getId()).orElseThrow().getDeletedAt());
        assertEquals(deletedAt, histories.findById(trashed.getId()).orElseThrow().getDeletedAt());
        assertEquals(source.getId(), histories.findById(unrelated.getId()).orElseThrow().getStory().getId());
    }

    @Test void historyFollowsTargetStoryTrashLifecycle() {
        chapterService.updateChapter(moved.getId(), moveRequest());
        storyService.deleteStory(source.getId());
        reload();
        assertNull(histories.findById(active.getId()).orElseThrow().getDeletedAt());
        assertNotNull(histories.findById(unrelated.getId()).orElseThrow().getDeletedAt());
        storyService.restoreStory(source.getId());
        reload();
        assertNull(histories.findById(active.getId()).orElseThrow().getDeletedAt());
        assertEquals(deletedAt, histories.findById(trashed.getId()).orElseThrow().getDeletedAt());
        storyService.deleteStory(source.getId());
        storyService.deleteForceStory(source.getId());
        reload();
        assertTrue(histories.existsById(active.getId()));
        assertTrue(histories.existsById(trashed.getId()));
        storyService.deleteStory(target.getId());
        reload();
        assertNotNull(histories.findById(active.getId()).orElseThrow().getDeletedAt());
        storyService.restoreStory(target.getId());
        reload();
        assertNull(histories.findById(active.getId()).orElseThrow().getDeletedAt());
        assertEquals(deletedAt, histories.findById(trashed.getId()).orElseThrow().getDeletedAt());
        storyService.deleteStory(target.getId());
        storyService.deleteForceStory(target.getId());
        reload();
        assertFalse(histories.existsById(active.getId()));
        assertFalse(histories.existsById(trashed.getId()));
    }

    @Test void rejectedMoveLeavesHistoryAndChapterInSourceStory() {
        chapter(target, 1L);
        reload();
        assertThrows(IllegalArgumentException.class,
                () -> chapterService.updateChapter(moved.getId(), moveRequest()));
        reload();
        assertEquals(source.getId(), chapters.findById(moved.getId()).orElseThrow().getStory().getId());
        assertEquals(source.getId(), histories.findById(active.getId()).orElseThrow().getStory().getId());
        assertEquals(source.getId(), histories.findById(trashed.getId()).orElseThrow().getStory().getId());
    }

    private void reload() {
        em.flush();
        em.clear();
    }

    private ChapterUpdateRequest moveRequest() {
        var request = new ChapterUpdateRequest();
        request.setStoryId(target.getId());
        request.setTitle("Chương X");
        request.setChapterNumber(1L);
        request.setPublished(false);
        return request;
    }

    private Story story(String title) {
        Story story = new Story();
        story.setTitle(title);
        return stories.saveAndFlush(story);
    }

    private Chapter chapter(Story story, Long number) {
        Chapter chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương " + number);
        chapter.setChapterNumber(number);
        chapter.setPublished(false);
        return chapters.saveAndFlush(chapter);
    }

    private ReadingHistory history(Chapter chapter, User user, LocalDateTime deleted) {
        ReadingHistory history = new ReadingHistory();
        history.setStory(chapter.getStory());
        history.setChapter(chapter);
        history.setUser(user);
        history.setPageNumber(7);
        history.setDeletedAt(deleted);
        return histories.saveAndFlush(history);
    }
}
