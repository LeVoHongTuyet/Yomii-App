package com.yomii_app.backend;

import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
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

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

// Q19: hộp xác nhận xóa, khôi phục, xóa vĩnh viễn của yêu thích và lịch sử đọc nêu tên truyện và người dùng
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:confirm_modal_names;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class ConfirmModalNamesTests {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired StoryRepository stories;
    @Autowired FavoriteRepository favorites;
    @Autowired ReadingHistoryRepository histories;
    MockMvc mvc;
    User reader;
    Story story;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        reader = new User();
        reader.setUsername("ban-doc-thu");
        reader.setPassword("x");
        users.saveAndFlush(reader);
        story = new Story();
        story.setTitle("Truyện có tên rõ");
        stories.saveAndFlush(story);
    }

    @Test void favoriteModalsNameStoryAndUser() throws Exception {
        Favorite active = new Favorite();
        active.setUser(reader);
        active.setStory(story);
        favorites.saveAndFlush(active);
        named("/admin/favorites", "deleteFavorite" + active.getId());

        active.setDeletedAt(LocalDateTime.now());
        favorites.saveAndFlush(active);
        named("/admin/favorites-trash", "restoreFavorite" + active.getId());
        named("/admin/favorites-trash", "forceFavorite" + active.getId());
    }

    @Test void readingHistoryModalsNameStoryAndUser() throws Exception {
        ReadingHistory history = new ReadingHistory();
        history.setUser(reader);
        history.setStory(story);
        histories.saveAndFlush(history);
        named("/admin/reading-histories", "deleteReadingHistory" + history.getId());

        history.setDeletedAt(LocalDateTime.now());
        histories.saveAndFlush(history);
        named("/admin/reading-histories-trash", "restoreReadingHistory" + history.getId());
        named("/admin/reading-histories-trash", "forceReadingHistory" + history.getId());
    }

    private void named(String page, String modalId) throws Exception {
        String html = mvc.perform(get(page)).andReturn().getResponse().getContentAsString();
        int start = html.indexOf("id=\"" + modalId + "\"");
        assertTrue(start >= 0, page + ": không thấy hộp " + modalId);
        int end = html.indexOf("</form>", start);
        String modal = html.substring(start, end);
        assertTrue(modal.contains("Truyện có tên rõ"), modalId + " phải nêu tên truyện");
        assertTrue(modal.contains("ban-doc-thu"), modalId + " phải nêu người dùng");
    }
}
