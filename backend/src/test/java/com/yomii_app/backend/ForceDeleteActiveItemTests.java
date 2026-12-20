package com.yomii_app.backend;

import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.ChapterPageRepository;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.FavoriteRepository;
import com.yomii_app.backend.repository.ReadingHistoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

// Q12: bấm Xóa vĩnh viễn với mục đã được khôi phục (vd. ở tab khác) thì báo lỗi trên trang thùng rác, không ra 500
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:force_active;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class ForceDeleteActiveItemTests {
    private static final String MESSAGE = "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn";

    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired ChapterPageRepository pages;
    @Autowired CommentRepository comments;
    @Autowired FavoriteRepository favorites;
    @Autowired ReadingHistoryRepository histories;
    MockMvc mvc;
    User reader;
    Story story;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        reader = new User();
        reader.setUsername("reader");
        reader.setPassword("x");
        users.saveAndFlush(reader);
        story = new Story();
        story.setTitle("Truyện");
        stories.saveAndFlush(story);
    }

    @Test void activeCommentIsNotDeleted() throws Exception {
        var comment = new Comment();
        comment.setUser(reader);
        comment.setStory(story);
        comment.setContent("Hay");
        comment.setStatus(true);
        comments.saveAndFlush(comment);
        refused("/admin/comments/" + comment.getId() + "/force", "/admin/comments-trash");
        assertTrue(comments.existsById(comment.getId()));
    }

    @Test void activeFavoriteIsNotDeleted() throws Exception {
        var favorite = new Favorite();
        favorite.setUser(reader);
        favorite.setStory(story);
        favorites.saveAndFlush(favorite);
        refused("/admin/favorites/" + favorite.getId() + "/force", "/admin/favorites-trash");
        assertTrue(favorites.existsById(favorite.getId()));
    }

    @Test void activeReadingHistoryIsNotDeleted() throws Exception {
        var history = new ReadingHistory();
        history.setUser(reader);
        history.setStory(story);
        histories.saveAndFlush(history);
        refused("/admin/reading-histories/" + history.getId() + "/force", "/admin/reading-histories-trash");
        assertTrue(histories.existsById(history.getId()));
    }

    @Test void activeChapterPageIsNotDeleted() throws Exception {
        var chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương 1");
        chapter.setChapterNumber(1L);
        chapters.saveAndFlush(chapter);
        var page = new ChapterPage();
        page.setChapter(chapter);
        page.setPageNumber(1);
        page.setImageUrl("https://example.com/1.png");
        pages.saveAndFlush(page);
        refused("/admin/pages/" + page.getId() + "/force", "/admin/pages-trash");
        assertTrue(pages.existsById(page.getId()));
    }

    private void refused(String url, String trash) throws Exception {
        mvc.perform(post(url).with(csrf()))
                .andExpect(redirectedUrl(trash))
                .andExpect(flash().attribute("formError", MESSAGE));
    }
}
