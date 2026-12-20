package com.yomii_app.backend;

import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Q7: form tạo/sửa truyện báo lỗi hoặc lưu xong vẫn giữ trang và bộ lọc của danh sách
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:story_list_context;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class StoryListContextTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired CategoryRepository categories;
    MockMvc mvc;

    Category fantasy;
    List<Story> fantasyStories = new ArrayList<>();

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        fantasy = category("Giả tưởng");
        Category other = category("Khác");
        for (int i = 1; i <= 25; i++) {
            fantasyStories.add(story("Giả tưởng " + i, fantasy, "Hoàn thành"));
            story("Khác " + i, other, "Đang cập nhật");
        }
    }

    @Test void listPageCarriesItsQueryIntoTheForms() throws Exception {
        var result = mvc.perform(get("/admin/stories").param("category", fantasy.getId().toString()).param("page", "1"))
                .andExpect(status().isOk()).andReturn();
        String query = "page=1&category=" + fantasy.getId();
        assertEquals(query, result.getModelAndView().getModel().get("listQuery"));
        String html = result.getResponse().getContentAsString();
        assertTrue(html.contains("name=\"listQuery\" value=\"" + query.replace("&", "&amp;") + "\""),
                "Form tạo và sửa có ô ẩn mang chuỗi lọc");
    }

    @Test void failedEditKeepsPageAndFilters() throws Exception {
        // Truyện thứ 15 từ trên xuống (sắp theo id giảm dần) nằm ở trang 2 của bộ lọc
        Story target = fantasyStories.get(10);
        String query = "page=1&category=" + fantasy.getId() + "&status=" + encode("Hoàn thành");
        var result = mvc.perform(update(target, " ", query)).andExpect(status().isOk()).andReturn();
        Map<String, Object> model = result.getModelAndView().getModel();

        Page<?> page = (Page<?>) model.get("storyPage");
        assertNotNull(page, "Danh sách vẫn được chia trang");
        assertEquals(1, page.getNumber());
        assertEquals(10, page.getNumberOfElements());
        assertEquals(25, page.getTotalElements(), "Chỉ đếm truyện đúng bộ lọc");
        assertEquals(fantasy.getId().toString(), model.get("filterCategory"));
        assertEquals("Hoàn thành", model.get("filterStatus"));
        assertEquals("editStory" + target.getId(), model.get("openModal"));
        assertTrue(result.getResponse().getContentAsString().contains("id=\"editStory" + target.getId() + "\""),
                "Modal sửa của truyện có trên trang để mở lại");
        assertEquals(10, ((Map<?, ?>) model.get("deleteCounts")).size(), "Chỉ đếm dữ liệu cho truyện trên trang");
    }

    @Test void failedCreateKeepsPageAndFilters() throws Exception {
        String query = "keyword=" + encode("Giả") + "&page=2";
        var result = mvc.perform(multipart("/admin/stories").with(csrf())
                        .param("title", " ").param("status", "Đang cập nhật").param("published", "false")
                        .param("type", "NOVEL").param("hasChapters", "true")
                        .param("categoryIds", fantasy.getId().toString()).param("listQuery", query))
                .andExpect(status().isOk()).andReturn();
        Map<String, Object> model = result.getModelAndView().getModel();
        assertEquals(2, ((Page<?>) model.get("storyPage")).getNumber());
        assertEquals("Giả", model.get("keyword"));
        assertEquals("createStory", model.get("openModal"));
    }

    @Test void savedEditReturnsToSamePageAndFilters() throws Exception {
        Story target = fantasyStories.get(10);
        String query = "page=1&category=" + fantasy.getId() + "&status=" + encode("Hoàn thành");
        mvc.perform(update(target, "Tên mới", query))
                .andExpect(redirectedUrl("/admin/stories?" + query));
    }

    @Test void missingOrBrokenQueryFallsBackToFirstPage() throws Exception {
        Story target = fantasyStories.get(0);
        mvc.perform(update(target, "Tên mới", null)).andExpect(redirectedUrl("/admin/stories"));
        mvc.perform(update(target, "Tên mới 2", "page=abc&evil=1&category=%ZZ"))
                .andExpect(redirectedUrl("/admin/stories"));
        var model = mvc.perform(update(target, " ", "page=-5")).andReturn().getModelAndView().getModel();
        assertEquals(0, ((Page<?>) model.get("storyPage")).getNumber());
    }

    // Q9: giá trị lạ ở ô lọc bị bỏ qua như chưa chọn, không lọc nhầm thành Bản nháp hay ra danh sách rỗng
    @Test void unknownFilterValuesAreIgnored() throws Exception {
        Story shown = fantasyStories.get(0);
        shown.setPublished(true);
        stories.saveAndFlush(shown);

        for (String[] filter : List.of(new String[]{"published", "abc"}, new String[]{"status", "Xong rồi"},
                new String[]{"format", "manga"}, new String[]{"category", "xyz"})) {
            var model = mvc.perform(get("/admin/stories").param(filter[0], filter[1]))
                    .andExpect(status().isOk()).andReturn().getModelAndView().getModel();
            assertEquals(50, ((Page<?>) model.get("storyPage")).getTotalElements(), filter[0] + "=" + filter[1]);
            assertEquals("", model.get("listQuery"), "Không mang giá trị lạ sang form");
        }
        var model = mvc.perform(get("/admin/stories").param("published", "abc")).andReturn().getModelAndView().getModel();
        assertEquals("", model.get("filterPublished"), "Ô chọn hiện Đăng & nháp");

        // Giá trị đúng vẫn lọc như trước
        var drafts = mvc.perform(get("/admin/stories").param("published", "false")).andReturn().getModelAndView().getModel();
        assertEquals(49, ((Page<?>) drafts.get("storyPage")).getTotalElements());
        var done = mvc.perform(get("/admin/stories").param("status", "Hoàn thành")).andReturn().getModelAndView().getModel();
        assertEquals(25, ((Page<?>) done.get("storyPage")).getTotalElements());
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder update(Story story, String title, String listQuery) {
        var request = multipart("/admin/stories/{id}/update", story.getId()).with(csrf())
                .param("title", title).param("status", story.getStatus()).param("published", "false")
                .param("type", "NOVEL").param("hasChapters", "true")
                .param("categoryIds", story.getCategories().iterator().next().getId().toString());
        if (listQuery != null) {
            request.param("listQuery", listQuery);
        }
        return request;
    }

    private static String encode(String value) {
        return org.springframework.web.util.UriUtils.encodeQueryParam(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    private Category category(String name) {
        Category category = new Category();
        category.setName(name);
        category.setSlug(name.equals("Khác") ? "khac" : "gia-tuong");
        category.setStatus(true);
        return categories.saveAndFlush(category);
    }

    private Story story(String title, Category category, String status) {
        Story story = new Story();
        story.setTitle(title);
        story.setSlug(org.springframework.util.StringUtils.replace(title.toLowerCase(), " ", "-") + "-" + System.nanoTime());
        story.setStatus(status);
        story.setType("NOVEL");
        story.setPublished(false);
        story.setCategories(new java.util.LinkedHashSet<>(Set.of(category)));
        return stories.saveAndFlush(story);
    }
}
