package com.yomii_app.backend;

import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import com.yomii_app.backend.service.ChapterService;
import com.yomii_app.backend.service.StoryService;
import com.yomii_app.backend.service.UserService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

// Q13: chuyển chương vào thùng rác kéo theo lịch sử đọc của chương; khôi phục đưa về đúng những mục đó
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:chapter_history_trash;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class ChapterHistoryTrashTests {
    @Autowired UserRepository users;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired ReadingHistoryRepository histories;
    @Autowired ChapterService chapterService;
    @Autowired UserService userService;
    @Autowired StoryService storyService;
    @Autowired EntityManager em;

    User reader;
    Story story;
    Chapter one;
    Chapter two;

    @BeforeEach void setUp() {
        reader = user("reader");
        story = new Story();
        story.setTitle("Truyện");
        story.setHasChapters(true);
        stories.saveAndFlush(story);
        one = chapter(1);
        two = chapter(2);
    }

    @Test void trashingChapterTrashesItsHistoriesAndRestoreBringsThemBack() {
        ReadingHistory onOne = history(reader, one);
        ReadingHistory onTwo = history(user("other"), two);
        assertEquals(1L, chapterService.countChapterData(one, "active").get("Lịch sử đọc"), "Hộp xác nhận báo trước");

        chapterService.deleteChapter(one.getId());
        reload();
        LocalDateTime time = chapters.findById(one.getId()).orElseThrow().getDeletedAt();
        assertEquals(time, histories.findById(onOne.getId()).orElseThrow().getDeletedAt());
        assertNull(histories.findById(onTwo.getId()).orElseThrow().getDeletedAt(), "Không đụng chương khác");
        assertEquals(1L, chapterService.countChapterData(chapters.findById(one.getId()).orElseThrow(), "restore").get("Lịch sử đọc"));

        chapterService.restoreChapter(one.getId());
        reload();
        assertNull(histories.findById(onOne.getId()).orElseThrow().getDeletedAt());
    }

    @Test void historyOfTrashedUserWaitsForTheUser() {
        ReadingHistory read = history(reader, one);
        userService.deleteUser(reader.getId());
        reload();
        LocalDateTime userTime = users.findById(reader.getId()).orElseThrow().getDeletedAt();

        chapterService.deleteChapter(one.getId());
        chapterService.restoreChapter(one.getId());
        reload();
        assertEquals(userTime, histories.findById(read.getId()).orElseThrow().getDeletedAt(), "Vẫn theo người dùng");

        userService.restoreUser(reader.getId());
        reload();
        assertNull(histories.findById(read.getId()).orElseThrow().getDeletedAt());
    }

    @Test void restoringUserLeavesHistoryOfTrashedChapterWithTheChapter() {
        ReadingHistory read = history(reader, one);
        userService.deleteUser(reader.getId());
        reload();
        // Chương bị xóa sau người dùng: lịch sử đang theo người dùng
        chapterService.deleteChapter(one.getId());
        reload();
        LocalDateTime chapterTime = chapters.findById(one.getId()).orElseThrow().getDeletedAt();

        userService.restoreUser(reader.getId());
        reload();
        assertEquals(chapterTime, histories.findById(read.getId()).orElseThrow().getDeletedAt(),
                "Chương còn trong thùng rác thì lịch sử chuyển sang chờ chương");

        chapterService.restoreChapter(one.getId());
        reload();
        assertNull(histories.findById(read.getId()).orElseThrow().getDeletedAt());
    }

    @Test void restoringStoryLeavesHistoryOfSeparatelyTrashedChapter() {
        ReadingHistory read = history(reader, one);
        chapterService.deleteChapter(one.getId());
        reload();
        // Mốc xóa tính tới giây: lùi mốc của chương để không trùng giây với lúc xóa truyện
        LocalDateTime chapterTime = chapters.findById(one.getId()).orElseThrow().getDeletedAt().minusMinutes(1);
        chapters.findById(one.getId()).orElseThrow().setDeletedAt(chapterTime);
        histories.findById(read.getId()).orElseThrow().setDeletedAt(chapterTime);
        reload();

        storyService.deleteStory(story.getId());
        reload();
        storyService.restoreStory(story.getId());
        reload();
        assertEquals(chapterTime, histories.findById(read.getId()).orElseThrow().getDeletedAt());
        assertNotNull(chapters.findById(one.getId()).orElseThrow().getDeletedAt());
    }

    private void reload() {
        em.flush();
        em.clear();
    }

    private User user(String name) {
        User user = new User();
        user.setUsername(name);
        user.setPassword("x");
        return users.saveAndFlush(user);
    }

    private Chapter chapter(long number) {
        Chapter chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương " + number);
        chapter.setChapterNumber(number);
        return chapters.saveAndFlush(chapter);
    }

    private ReadingHistory history(User user, Chapter chapter) {
        ReadingHistory history = new ReadingHistory();
        history.setUser(user);
        history.setStory(story);
        history.setChapter(chapter);
        return histories.saveAndFlush(history);
    }
}
