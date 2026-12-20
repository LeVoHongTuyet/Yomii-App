package com.yomii_app.backend;

import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.FavoriteRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.UserRepository;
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
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Q4: sửa bình luận / yêu thích của người dùng hoặc truyện đang trong thùng rác
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:trashed_owner_edit;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class TrashedOwnerEditTests {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired StoryRepository stories;
    @Autowired CommentRepository comments;
    @Autowired FavoriteRepository favorites;
    @Autowired EntityManager em;
    MockMvc mvc;

    User trashedUser;
    User activeUser;
    Story story;
    Story trashedStory;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        // Người dùng đang hoạt động được tạo trước nên đứng đầu danh sách chọn
        activeUser = user("aaa-active", null);
        trashedUser = user("zzz-trashed", LocalDateTime.now());
        story = story("Truyện còn", null);
        trashedStory = story("Truyện đã xóa", LocalDateTime.now());
    }

    @Test void commentOfTrashedUserCanBeHiddenWithoutChangingOwner() throws Exception {
        Comment comment = comment(trashedUser, story);
        mvc.perform(post("/admin/comments/{id}/update", comment.getId()).with(csrf())
                        .param("userId", trashedUser.getId()).param("storyId", story.getId().toString())
                        .param("content", "Nội dung mới").param("status", "false"))
                .andExpect(redirectedUrl("/admin/comments"));
        em.flush(); em.clear();
        Comment saved = comments.findById(comment.getId()).orElseThrow();
        assertEquals(trashedUser.getId(), saved.getUser().getId());
        assertFalse(saved.getStatus());
        assertEquals("Nội dung mới", saved.getContent());
    }

    // Q15: form sửa không còn gửi userId, storyId
    @Test void commentEditFormWithoutOwnerFieldsSaves() throws Exception {
        Comment comment = comment(activeUser, story);
        mvc.perform(post("/admin/comments/{id}/update", comment.getId()).with(csrf())
                        .param("content", "Chỉ sửa nội dung").param("status", "false"))
                .andExpect(redirectedUrl("/admin/comments"));
        em.flush(); em.clear();
        Comment saved = comments.findById(comment.getId()).orElseThrow();
        assertEquals(activeUser.getId(), saved.getUser().getId());
        assertEquals("Chỉ sửa nội dung", saved.getContent());
        assertFalse(saved.getStatus());
    }

    @Test void commentOnTrashedStoryCanStillBeEdited() throws Exception {
        Comment comment = comment(activeUser, trashedStory);
        mvc.perform(post("/admin/comments/{id}/update", comment.getId()).with(csrf())
                        .param("userId", activeUser.getId()).param("storyId", trashedStory.getId().toString())
                        .param("content", "Đã sửa").param("status", "true"))
                .andExpect(redirectedUrl("/admin/comments"));
    }

    // Q15: không đổi được người viết và truyện của bình luận, kể cả gửi tay userId/storyId
    @Test void commentOwnerAndStoryCannotBeChanged() throws Exception {
        Comment comment = comment(activeUser, story);
        mvc.perform(post("/admin/comments/{id}/update", comment.getId()).with(csrf())
                        .param("userId", trashedUser.getId()).param("storyId", trashedStory.getId().toString())
                        .param("content", "Nội dung sửa").param("status", "true"))
                .andExpect(redirectedUrl("/admin/comments"));
        em.flush(); em.clear();
        Comment saved = comments.findById(comment.getId()).orElseThrow();
        assertEquals(activeUser.getId(), saved.getUser().getId());
        assertEquals(story.getId(), saved.getStory().getId());
        assertEquals("Nội dung sửa", saved.getContent());
    }

    @Test void failedEditKeepsTrashedOwnerSelected() throws Exception {
        Comment comment = comment(trashedUser, story);
        // Nội dung trống làm form báo lỗi và mở lại modal
        String html = mvc.perform(post("/admin/comments/{id}/update", comment.getId()).with(csrf())
                        .param("userId", trashedUser.getId()).param("storyId", story.getId().toString())
                        .param("content", " ").param("status", "false"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // Q15: người viết chỉ để xem, không còn ô chọn
        assertFalse(html.contains("id=\"editCommentuserId" + comment.getId() + "\""), "Không còn ô chọn người dùng");
        assertTrue(html.contains("value=\"" + trashedUser.getUsername() + " (trong thùng rác)\""),
                "Người viết trong thùng rác vẫn hiện sau khi báo lỗi");
    }

    @Test void favoriteOfTrashedUserCanBeSavedUnchanged() throws Exception {
        Favorite favorite = favorite(trashedUser, story);
        mvc.perform(post("/admin/favorites/{id}/update", favorite.getId()).with(csrf())
                        .param("userId", trashedUser.getId()).param("storyId", story.getId().toString()))
                .andExpect(redirectedUrl("/admin/favorites"));
    }

    @Test void failedFavoriteEditKeepsTrashedOwnerSelected() throws Exception {
        Favorite favorite = favorite(trashedUser, story);
        Favorite other = favorite(trashedUser, trashedStory);
        // Đổi sang truyện đã có lượt yêu thích của cùng người dùng → lỗi trùng
        String html = mvc.perform(post("/admin/favorites/{id}/update", favorite.getId()).with(csrf())
                        .param("userId", trashedUser.getId()).param("storyId", other.getStory().getId().toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String select = selectBlock(html, "editFavoriteuserId" + favorite.getId());
        assertTrue(select.contains("value=\"" + trashedUser.getId() + "\" selected=\"selected\""));
        assertFalse(select.contains("value=\"" + activeUser.getId() + "\" selected"));
    }

    private static String selectBlock(String html, String id) {
        int start = html.indexOf("id=\"" + id + "\"");
        assertTrue(start > 0, "Không thấy ô chọn " + id);
        return html.substring(start, html.indexOf("</select>", start));
    }

    private User user(String name, LocalDateTime deletedAt) {
        User user = new User();
        user.setUsername(name);
        user.setPassword("x");
        user.setDeletedAt(deletedAt);
        return users.saveAndFlush(user);
    }

    private Story story(String title, LocalDateTime deletedAt) {
        Story story = new Story();
        story.setTitle(title);
        story.setDeletedAt(deletedAt);
        return stories.saveAndFlush(story);
    }

    private Comment comment(User user, Story story) {
        Comment comment = new Comment();
        comment.setUser(user);
        comment.setStory(story);
        comment.setContent("Bình luận cũ");
        comment.setStatus(true);
        return comments.saveAndFlush(comment);
    }

    private Favorite favorite(User user, Story story) {
        Favorite favorite = new Favorite();
        favorite.setUser(user);
        favorite.setStory(story);
        return favorites.saveAndFlush(favorite);
    }
}
