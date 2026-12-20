package com.yomii_app.backend;

import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:favorite_sort;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class FavoriteSortValidationTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired UserRepository users;
    @Autowired FavoriteRepository favorites;
    MockMvc mvc;
    Favorite favorite;
    Story liked;
    Story unliked;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        liked = new Story();
        liked.setTitle("A có lượt thích");
        stories.saveAndFlush(liked);
        unliked = new Story();
        unliked.setTitle("B chưa có lượt thích");
        stories.saveAndFlush(unliked);
        User user = new User();
        user.setUsername("sort-reader");
        users.saveAndFlush(user);
        favorite = new Favorite();
        favorite.setUser(user);
        favorite.setStory(liked);
        favorites.saveAndFlush(favorite);
    }

    @ParameterizedTest
    @CsvSource({
            "create, asc, abc, asc", "update, asc, abc, asc",
            "create, desc, abc, desc", "update, desc, abc, desc",
            "create, asc, -1, asc", "update, asc, -1, asc",
            "create, desc, -1, desc", "update, desc, -1, desc",
            "create, invalid, -1, desc", "update, invalid, -1, desc",
            "create, '', -1, desc", "update, '', -1, desc"
    })
    void failedFormsRetainSortAndRanking(String action, String sort, String storyId, String expected) throws Exception {
        String path = "create".equals(action) ? "/admin/favorites"
                : "/admin/favorites/" + favorite.getId() + "/update";
        var request = post(path).with(csrf())
                .param("userId", favorite.getUser().getId()).param("storyId", storyId);
        if (!sort.isEmpty()) request.param("sort", sort);
        var result = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(view().name("admin/favorites/index"))
                .andExpect(model().attributeExists("formError"))
                .andExpect(model().attribute("sort", expected))
                .andExpect(model().attribute("openModal", "create".equals(action)
                        ? "createFavorite" : "editFavorite" + favorite.getId()))
                .andReturn();
        String html = result.getResponse().getContentAsString();
        // Trang là HTML5, dùng kiểm tra HTML thay vì bộ phân tích XPath/XML.
        assertEquals(2, Pattern.compile("<input[^>]*name=\"sort\"[^>]*value=\"" + expected + "\"[^>]*>")
                .matcher(html).results().count());
        assertTrue(Pattern.compile("<option[^>]*value=\"" + expected + "\"[^>]*selected[^>]*>")
                .matcher(html).find());
        @SuppressWarnings("unchecked")
        var ranked = (List<Story>) result.getModelAndView().getModel().get("favoriteStories");
        assertEquals("asc".equals(expected) ? List.of(unliked.getId(), liked.getId())
                : List.of(liked.getId(), unliked.getId()), ranked.stream().map(Story::getId).toList());
        assertEquals(1, favorites.count());
    }

    // Q20: lưu thành công cũng quay về đúng kiểu sắp xếp đang chọn
    @ParameterizedTest
    @CsvSource({"asc, /admin/favorites?sort=asc", "desc, /admin/favorites", "invalid, /admin/favorites"})
    void savedFormsReturnToSameSort(String sort, String expectedUrl) throws Exception {
        mvc.perform(post("/admin/favorites/" + favorite.getId() + "/update").with(csrf())
                        .param("userId", favorite.getUser().getId())
                        .param("storyId", favorite.getStory().getId().toString()).param("sort", sort))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl(expectedUrl));
        mvc.perform(post("/admin/favorites").with(csrf())
                        .param("userId", favorite.getUser().getId())
                        .param("storyId", unliked.getId().toString()).param("sort", sort))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl(expectedUrl));
        favorites.deleteAll(favorites.findByStory_Id(unliked.getId()));
    }
}
