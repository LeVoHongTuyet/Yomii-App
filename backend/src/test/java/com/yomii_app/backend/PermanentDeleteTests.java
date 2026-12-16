package com.yomii_app.backend;

import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.*;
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

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:permanent_delete;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class PermanentDeleteTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired ChapterPageRepository pages;
    @Autowired FavoriteRepository favorites;
    @Autowired UserRepository users;
    MockMvc mvc;
    Story story;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        story = new Story();
        story.setTitle("Truyện A");
        story.setDeletedAt(LocalDateTime.now());
        stories.saveAndFlush(story);
    }

    private Chapter trashedChapter() {
        var chapter = new Chapter();
        chapter.setTitle("Chương 1");
        chapter.setStory(story);
        chapter.setDeletedAt(LocalDateTime.now());
        return chapters.saveAndFlush(chapter);
    }

    @Test void storyWithChaptersAndFavoritesIsKeptWithAMessage() throws Exception {
        trashedChapter();
        var favorite = new Favorite();
        favorite.setStory(story);
        favorites.saveAndFlush(favorite);
        mvc.perform(post("/admin/stories/{id}/force", story.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/stories-trash"))
                .andExpect(flash().attribute("formError", containsString("chương, lượt yêu thích")));
        assertTrue(stories.existsById(story.getId()));
    }

    @Test void chapterWithPagesIsKeptWithAMessage() throws Exception {
        var chapter = trashedChapter();
        var page = new ChapterPage();
        page.setChapter(chapter);
        pages.saveAndFlush(page);
        mvc.perform(post("/admin/chapters/{id}/force", chapter.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/chapters-trash"))
                .andExpect(flash().attribute("formError", containsString("trang truyện")));
        assertTrue(chapters.existsById(chapter.getId()));
    }

    @Test void userWithFavoritesIsKeptWithAMessage() throws Exception {
        var user = new User();
        user.setUsername("reader");
        user.setDeletedAt(LocalDateTime.now());
        users.saveAndFlush(user);
        var favorite = new Favorite();
        favorite.setUser(user);
        favorites.saveAndFlush(favorite);
        mvc.perform(post("/admin/users/{id}/force", user.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/users-trash"))
                .andExpect(flash().attribute("formError", containsString("lượt yêu thích")));
        assertTrue(users.existsById(user.getId()));
    }

    @Test void restoringAPageOfATrashedChapterShowsAMessage() throws Exception {
        var page = new ChapterPage();
        page.setChapter(trashedChapter());
        page.setDeletedAt(LocalDateTime.now());
        pages.saveAndFlush(page);
        mvc.perform(post("/admin/pages/{id}/restore", page.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/pages-trash"))
                .andExpect(flash().attributeExists("formError"));
    }

    @Test void storyWithoutReferencesIsDeleted() throws Exception {
        mvc.perform(post("/admin/stories/{id}/force", story.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/stories-trash"))
                .andExpect(flash().attributeCount(0));
        assertFalse(stories.existsById(story.getId()));
    }
}
