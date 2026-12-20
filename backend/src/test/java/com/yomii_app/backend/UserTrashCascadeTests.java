package com.yomii_app.backend;

import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.FavoriteRepository;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import com.yomii_app.backend.service.CommentService;
import com.yomii_app.backend.service.FavoriteService;
import com.yomii_app.backend.service.ReadingHistoryService;
import com.yomii_app.backend.service.StoryService;
import com.yomii_app.backend.service.TrashedUserCleanup;
import com.yomii_app.backend.service.UserService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

// Q5: xóa mềm người dùng kéo theo bình luận, yêu thích, lịch sử đọc; khôi phục đưa về đúng những mục đó
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:user_trash_cascade;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class UserTrashCascadeTests {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired StoryRepository stories;
    @Autowired CommentRepository comments;
    @Autowired FavoriteRepository favorites;
    @Autowired ReadingHistoryRepository histories;
    @Autowired UserService userService;
    @Autowired StoryService storyService;
    @Autowired CommentService commentService;
    @Autowired FavoriteService favoriteService;
    @Autowired ReadingHistoryService historyService;
    @Autowired TrashedUserCleanup cleanup;
    @Autowired EntityManager em;
    MockMvc mvc;

    User reader;
    User other;
    Story story;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        reader = user("reader");
        other = user("other");
        story = story("Truyện");
    }

    @Test void trashingUserTrashesTheirActivityAndDashboardStopsCountingIt() throws Exception {
        Comment mine = comment(reader, story);
        Favorite liked = favorite(reader, story);
        ReadingHistory read = history(reader, story);
        Comment theirs = comment(other, story);
        Map<String, Object> before = dashboard();

        userService.deleteUser(reader.getId());
        reload();

        LocalDateTime userTime = users.findById(reader.getId()).orElseThrow().getDeletedAt();
        assertNotNull(userTime);
        assertEquals(userTime, comments.findById(mine.getId()).orElseThrow().getDeletedAt());
        assertEquals(userTime, favorites.findById(liked.getId()).orElseThrow().getDeletedAt());
        assertEquals(userTime, histories.findById(read.getId()).orElseThrow().getDeletedAt());
        assertNull(comments.findById(theirs.getId()).orElseThrow().getDeletedAt(), "Không đụng dữ liệu người khác");

        Map<String, Object> after = dashboard();
        assertEquals((Long) before.get("commentCount") - 1, after.get("commentCount"));
        assertEquals((Long) before.get("favoriteCount") - 1, after.get("favoriteCount"));
        assertEquals((Long) before.get("readingCount") - 1, after.get("readingCount"));
    }

    @Test void restoringUserBringsBackOnlyWhatWasTrashedWithThem() {
        Comment mine = comment(reader, story);
        Comment trashedEarlier = comment(reader, story);
        trashedEarlier.setDeletedAt(LocalDateTime.now().minusDays(1).truncatedTo(ChronoUnit.SECONDS));
        comments.saveAndFlush(trashedEarlier);

        userService.deleteUser(reader.getId());
        reload();
        userService.restoreUser(reader.getId());
        reload();

        assertNull(users.findById(reader.getId()).orElseThrow().getDeletedAt());
        assertNull(comments.findById(mine.getId()).orElseThrow().getDeletedAt());
        assertNotNull(comments.findById(trashedEarlier.getId()).orElseThrow().getDeletedAt(),
                "Bình luận đã xóa riêng từ trước vẫn ở trong thùng rác");
    }

    @Test void singleItemCannotBeRestoredWhileItsUserIsTrashed() {
        Comment mine = comment(reader, story);
        Favorite liked = favorite(reader, story);
        ReadingHistory read = history(reader, story);
        userService.deleteUser(reader.getId());
        reload();

        String message = "Người dùng đang trong thùng rác. Hãy khôi phục người dùng trước.";
        assertEquals(message, assertThrows(IllegalStateException.class,
                () -> commentService.restoreComment(mine.getId())).getMessage());
        assertEquals(message, assertThrows(IllegalStateException.class,
                () -> favoriteService.restoreFavorite(liked.getId())).getMessage());
        assertEquals(message, assertThrows(IllegalStateException.class,
                () -> historyService.restoreReadingHistory(read.getId())).getMessage());
    }

    @Test void restoringStoryWaitsForTrashedUser() {
        Comment mine = comment(reader, story);
        // Truyện vào thùng rác trước, người dùng vào sau (mốc khác nhau)
        storyService.deleteStory(story.getId());
        reload();
        shiftTrash(story.getId(), mine.getId(), -10);
        userService.deleteUser(reader.getId());
        reload();

        storyService.restoreStory(story.getId());
        reload();
        Comment waiting = comments.findById(mine.getId()).orElseThrow();
        assertEquals(users.findById(reader.getId()).orElseThrow().getDeletedAt(), waiting.getDeletedAt(),
                "Bình luận chờ người dùng được khôi phục");

        userService.restoreUser(reader.getId());
        reload();
        assertNull(comments.findById(mine.getId()).orElseThrow().getDeletedAt());
    }

    @Test void restoringUserWaitsForTrashedStory() {
        Favorite liked = favorite(reader, story);
        userService.deleteUser(reader.getId());
        reload();
        storyService.deleteStory(story.getId());
        reload();

        userService.restoreUser(reader.getId());
        reload();
        assertEquals(stories.findById(story.getId()).orElseThrow().getDeletedAt(),
                favorites.findById(liked.getId()).orElseThrow().getDeletedAt(),
                "Lượt yêu thích chờ truyện được khôi phục");

        storyService.restoreStory(story.getId());
        reload();
        assertNull(favorites.findById(liked.getId()).orElseThrow().getDeletedAt());
    }

    @Test void cleanupMovesLeftoverActivityOfAlreadyTrashedUsers() {
        // Dữ liệu cũ: người dùng vào thùng rác trước bản sửa, bình luận và yêu thích vẫn đang hiện
        Comment leftover = comment(reader, story);
        Favorite leftoverLike = favorite(reader, story);
        ReadingHistory leftoverRead = history(reader, story);
        Comment trashedEarlier = comment(reader, story);
        LocalDateTime earlier = LocalDateTime.now().minusDays(3).truncatedTo(ChronoUnit.SECONDS);
        trashedEarlier.setDeletedAt(earlier);
        comments.saveAndFlush(trashedEarlier);
        Comment activeUsers = comment(other, story);
        User old = users.findById(reader.getId()).orElseThrow();
        LocalDateTime userTime = LocalDateTime.now().minusDays(1).truncatedTo(ChronoUnit.SECONDS);
        old.setDeletedAt(userTime);
        users.saveAndFlush(old);
        reload();

        assertEquals(3, cleanup.cleanUp());
        reload();
        assertEquals(userTime, comments.findById(leftover.getId()).orElseThrow().getDeletedAt());
        assertEquals(userTime, favorites.findById(leftoverLike.getId()).orElseThrow().getDeletedAt());
        assertEquals(userTime, histories.findById(leftoverRead.getId()).orElseThrow().getDeletedAt());
        assertEquals(earlier, comments.findById(trashedEarlier.getId()).orElseThrow().getDeletedAt(),
                "Mục đã xóa từ trước giữ mốc cũ");
        assertNull(comments.findById(activeUsers.getId()).orElseThrow().getDeletedAt(), "Không đụng người dùng đang hoạt động");

        assertEquals(0, cleanup.cleanUp(), "Chạy lại không đổi gì");

        // Khôi phục người dùng thì dữ liệu vừa dọn quay về
        userService.restoreUser(reader.getId());
        reload();
        assertNull(comments.findById(leftover.getId()).orElseThrow().getDeletedAt());
        assertNull(favorites.findById(leftoverLike.getId()).orElseThrow().getDeletedAt());
        assertEquals(earlier, comments.findById(trashedEarlier.getId()).orElseThrow().getDeletedAt());
    }

    private Map<String, Object> dashboard() throws Exception {
        return mvc.perform(get("/admin/dashboard")).andReturn().getModelAndView().getModel();
    }

    // Lùi mốc xóa của truyện và bình luận để giống hai lần xóa ở hai thời điểm
    private void shiftTrash(Long storyId, Long commentId, int seconds) {
        Story s = stories.findById(storyId).orElseThrow();
        LocalDateTime earlier = s.getDeletedAt().plusSeconds(seconds);
        s.setDeletedAt(earlier);
        stories.saveAndFlush(s);
        Comment c = comments.findById(commentId).orElseThrow();
        c.setDeletedAt(earlier);
        comments.saveAndFlush(c);
        reload();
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

    private Story story(String title) {
        Story s = new Story();
        s.setTitle(title);
        return stories.saveAndFlush(s);
    }

    private Comment comment(User user, Story story) {
        Comment c = new Comment();
        c.setUser(user);
        c.setStory(story);
        c.setContent("Hay");
        c.setStatus(true);
        return comments.saveAndFlush(c);
    }

    private Favorite favorite(User user, Story story) {
        Favorite f = new Favorite();
        f.setUser(user);
        f.setStory(story);
        return favorites.saveAndFlush(f);
    }

    private ReadingHistory history(User user, Story story) {
        ReadingHistory h = new ReadingHistory();
        h.setUser(user);
        h.setStory(story);
        return histories.saveAndFlush(h);
    }
}
