package com.yomii_app.backend;

import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.StoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:missing_resources;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class AdminMissingResourceTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    MockMvc mvc;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @ParameterizedTest
    @CsvSource({
            "stories, delete, stories", "stories, restore, stories-trash", "stories, force, stories-trash",
            "chapters, delete, chapters", "chapters, restore, chapters-trash", "chapters, force, chapters-trash",
            "pages, delete, pages", "pages, restore, pages-trash", "pages, force, pages-trash", "pages, move, pages",
            "users, delete, users", "users, restore, users-trash", "users, force, users-trash",
            "categories, delete, categories", "categories, restore, categories-trash", "categories, force, categories-trash"
    })
    void missingIdRedirectsWithError(String resource, String action, String destination) throws Exception {
        // Dùng context path thật để kiểm tra cả URL chuyển hướng khi triển khai.
        mvc.perform(post("/yomiiapp/admin/{resource}/{id}/{action}", resource, Long.MAX_VALUE, action)
                        .contextPath("/yomiiapp").param("direction", "up").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/yomiiapp/admin/" + destination))
                .andExpect(flash().attribute("formError", containsString("Không tìm thấy")))
                .andExpect(flash().attributeCount(1));
    }

    // Mở trang được chuyển tới: câu báo phải hiện đúng một lần
    @ParameterizedTest
    @CsvSource({"stories, delete", "stories, restore", "chapters, delete", "chapters, force", "pages, delete",
            "pages, move", "pages, restore", "users, delete", "users, force", "categories, delete", "categories, restore"})
    void redirectedPageShowsErrorOnce(String resource, String action) throws Exception {
        var result = mvc.perform(post("/admin/{resource}/{id}/{action}", resource, Long.MAX_VALUE, action)
                        .param("direction", "up").with(csrf()))
                .andExpect(status().is3xxRedirection()).andReturn();
        String message = (String) result.getFlashMap().get("formError");
        String page = mvc.perform(get(result.getResponse().getRedirectedUrl()).flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(1, page.split(java.util.regex.Pattern.quote(message), -1).length - 1,
                "Câu báo phải hiện đúng một lần trên trang " + resource);
    }

    @Test void missingStoryReturns404WithMessage() throws Exception {
        mvc.perform(get("/story/{id}", Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Không tìm thấy truyện đã chọn."));
    }

    @Test void malformedStoryIdStillReturns400() throws Exception {
        mvc.perform(get("/story/not-a-number")).andExpect(status().isBadRequest());
    }

    @Test void existingStoryStillReturnsData() throws Exception {
        Story story = new Story();
        story.setTitle("Truyện đang tồn tại");
        stories.saveAndFlush(story);
        mvc.perform(get("/story/{id}", story.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(story.getId()))
                .andExpect(jsonPath("$.title").value(story.getTitle()));
    }
}
