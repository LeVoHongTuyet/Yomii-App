package com.yomii_app.backend;

import com.yomii_app.backend.dto.request.CategoryCreationRequest;
import com.yomii_app.backend.dto.request.FavoriteCreationRequest;
import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.*;
import com.yomii_app.backend.service.CategoryService;
import com.yomii_app.backend.service.FavoriteService;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:review_fix;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(username = "admin", roles = "ADMIN")
class ReviewFixTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired UserRepository users;
    @Autowired FavoriteService favoriteService;
    @Autowired CategoryService categoryService;
    @Autowired com.yomii_app.backend.service.StoryService storyService;
    MockMvc mvc;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private Story story() {
        var story = new Story();
        story.setTitle("Truyện A");
        story.setType("COMIC");
        story.setHasChapters(true);
        return stories.saveAndFlush(story);
    }

    private User user(String username) {
        var user = new User();
        user.setUsername(username);
        user.setRole("ADMIN");
        return users.saveAndFlush(user);
    }

    @Test void favoriteCannotBeAddedTwice() {
        var request = new FavoriteCreationRequest();
        request.setUserId(user("reader").getId());
        request.setStoryId(story().getId());
        favoriteService.createFavorite(request);
        assertThrows(IllegalArgumentException.class, () -> favoriteService.createFavorite(request));
    }

    @Test void unknownOrTrashedStoryShowsAMessage() throws Exception {
        mvc.perform(get("/admin/chapters").param("storyId", "999"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"));
        var trashed = story();
        trashed.setDeletedAt(LocalDateTime.now());
        stories.saveAndFlush(trashed);
        mvc.perform(get("/admin/chapters").param("storyId", trashed.getId().toString()))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"));
    }

    @Test void adminCannotDeleteOwnAccount() throws Exception {
        var self = user("admin");
        var other = user("other");
        mvc.perform(post("/admin/users/{id}/delete", self.getId()).with(csrf()))
                .andExpect(flash().attributeExists("formError"));
        mvc.perform(post("/admin/users/{id}/delete", other.getId()).with(csrf()));
        assertNull(self.getDeletedAt());
        assertNotNull(other.getDeletedAt());
    }

    @Test void chaptersOfTrashedStoriesAreNotCounted() {
        var story = story();
        var chapter = new Chapter();
        chapter.setTitle("Chương 1");
        chapter.setStory(story);
        chapters.saveAndFlush(chapter);
        assertEquals(1, chapters.countByDeletedAtIsNullAndStory_DeletedAtIsNull());
        story.setDeletedAt(LocalDateTime.now());
        stories.saveAndFlush(story);
        assertEquals(0, chapters.countByDeletedAtIsNullAndStory_DeletedAtIsNull());
    }

    @Test void duplicateCategoryNamesAreRejectedAndSlugsStayUnique() {
        var request = new CategoryCreationRequest();
        request.setStatus(true);
        request.setName("Ma");
        assertEquals("ma", categoryService.createCategory(request).getSlug());
        assertThrows(IllegalArgumentException.class, () -> categoryService.createCategory(request));
        request.setName("Má");
        assertEquals("ma-2", categoryService.createCategory(request).getSlug());
    }
    @Test void storiesWithTheSameTitleGetDifferentSlugs() {
        var category = new CategoryCreationRequest();
        category.setStatus(true);
        category.setName("Phiêu lưu");
        var request = new com.yomii_app.backend.dto.request.StoryCreationRequest();
        request.setTitle("Truyện trùng");
        request.setStatus("Hoàn thành");
        request.setPublished(false);
        request.setType("COMIC");
        request.setHasChapters(true);
        request.setCategoryIds(java.util.Set.of(categoryService.createCategory(category).getId()));
        assertEquals("truyen-trung", storyService.createStory(request).getSlug());
        assertEquals("truyen-trung-2", storyService.createStory(request).getSlug());
    }
    @Test void categoryUsedByAStoryCannotBeTrashedUntilTheStoryIsGone() {
        var category = new CategoryCreationRequest();
        category.setStatus(true);
        category.setName("Kinh dị");
        Long categoryId = categoryService.createCategory(category).getId();
        var request = new com.yomii_app.backend.dto.request.StoryCreationRequest();
        request.setTitle("Truyện dùng thể loại");
        request.setStatus("Đang cập nhật");
        request.setPublished(false);
        request.setType("COMIC");
        request.setHasChapters(true);
        request.setCategoryIds(java.util.Set.of(categoryId));
        Long storyId = storyService.createStory(request).getId();
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> categoryService.deleteCategory(categoryId));
        assertTrue(error.getMessage().contains("1 truyện"));
        storyService.deleteStory(storyId);
        assertDoesNotThrow(() -> categoryService.deleteCategory(categoryId));
    }
}
