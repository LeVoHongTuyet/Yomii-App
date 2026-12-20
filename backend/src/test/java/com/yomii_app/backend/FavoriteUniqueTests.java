package com.yomii_app.backend;

import com.yomii_app.backend.dto.request.FavoriteCreationRequest;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.FavoriteRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import com.yomii_app.backend.service.FavoriteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

// Q16: DB không cho cùng một người dùng yêu thích một truyện hai lần, kể cả khi 2 request cùng lúc
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:favorite_unique;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
class FavoriteUniqueTests {
    @Autowired UserRepository users;
    @Autowired StoryRepository stories;
    @MockitoSpyBean FavoriteRepository favorites;
    @Autowired FavoriteService service;

    User reader;
    Story story;

    @BeforeEach void setUp() {
        favorites.deleteAll();
        reader = users.findByUsernameIgnoreCaseAndDeletedAtIsNull("reader").orElseGet(() -> {
            User user = new User();
            user.setUsername("reader");
            user.setPassword("x");
            return users.saveAndFlush(user);
        });
        story = new Story();
        story.setTitle("Truyện");
        stories.saveAndFlush(story);
    }

    @Test void databaseRejectsSecondFavoriteOfSameStory() {
        favorites.saveAndFlush(favorite());
        assertThrows(DataIntegrityViolationException.class, () -> favorites.saveAndFlush(favorite()));
    }

    @Test void concurrentDuplicateShowsFormErrorInsteadOfServerError() {
        favorites.saveAndFlush(favorite());
        // Giống request thứ hai chạy song song: kiểm tra trùng chưa thấy bản ghi của request đầu
        doReturn(false).when(favorites).existsByUser_IdAndStory_Id(any(), any());
        var request = new FavoriteCreationRequest();
        request.setUserId(reader.getId());
        request.setStoryId(story.getId());
        var error = assertThrows(IllegalArgumentException.class, () -> service.createFavorite(request));
        assertEquals("Người dùng đã yêu thích truyện này (kể cả trong thùng rác).", error.getMessage());
        assertEquals(1, favorites.findByStory_Id(story.getId()).size());
    }

    private Favorite favorite() {
        Favorite favorite = new Favorite();
        favorite.setUser(reader);
        favorite.setStory(story);
        return favorite;
    }
}
