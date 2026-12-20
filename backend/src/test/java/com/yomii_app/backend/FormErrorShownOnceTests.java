package com.yomii_app.backend;

import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.ChapterPageRepository;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.CommentRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.util.HtmlUtils;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

// Q18: form báo lỗi trong modal thì câu lỗi chỉ hiện một lần (trong modal), không lặp lại ở banner đầu trang
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:form_error_once;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class FormErrorShownOnceTests {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired ChapterPageRepository pages;
    @Autowired CommentRepository comments;
    MockMvc mvc;

    User reader;
    Category category;
    Story story;
    Chapter chapter;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        reader = new User();
        reader.setUsername("reader");
        reader.setPassword("x");
        users.saveAndFlush(reader);
        category = new Category();
        category.setName("Phiêu lưu");
        category.setSlug("phieu-luu");
        category.setStatus(true);
        categories.saveAndFlush(category);
        story = new Story();
        story.setTitle("Truyện tranh");
        story.setSlug("truyen-tranh");
        story.setType("COMIC");
        story.setHasChapters(true);
        story.setStatus("Đang cập nhật");
        story.setCategories(Set.of(category));
        stories.saveAndFlush(story);
        chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương 1");
        chapter.setChapterNumber(1L);
        chapters.saveAndFlush(chapter);
    }

    @Test void categoryForms() throws Exception {
        shownOnce(post("/admin/categories").param("name", " ").param("status", "true"));
        shownOnce(post("/admin/categories/{id}/update", category.getId()).param("name", " ").param("status", "true"));
    }

    @Test void storyForms() throws Exception {
        shownOnce(multipart("/admin/stories").param("title", " ").param("status", "Hoàn thành")
                .param("published", "false").param("type", "COMIC").param("hasChapters", "true")
                .param("categoryIds", category.getId().toString()));
        shownOnce(multipart("/admin/stories/{id}/update", story.getId()).param("title", " ")
                .param("status", "Hoàn thành").param("published", "false").param("type", "COMIC")
                .param("hasChapters", "true").param("categoryIds", category.getId().toString()));
    }

    @Test void chapterForms() throws Exception {
        shownOnce(multipart("/admin/chapters").param("storyId", story.getId().toString())
                .param("title", " ").param("chapterNumber", "2"));
        shownOnce(post("/admin/chapters/{id}/update", chapter.getId()).param("storyId", story.getId().toString())
                .param("title", " ").param("chapterNumber", "1").param("returnStoryId", story.getId().toString()));
    }

    @Test void chapterPageForms() throws Exception {
        ChapterPage page = new ChapterPage();
        page.setChapter(chapter);
        page.setPageNumber(1);
        page.setImageUrl("https://example.com/1.png");
        pages.saveAndFlush(page);
        shownOnce(multipart("/admin/pages").param("chapterId", chapter.getId().toString()));
        shownOnce(multipart("/admin/pages/{id}/update", page.getId()).param("pageNumber", "abc"));
    }

    @Test void userCommentAndFavoriteForms() throws Exception {
        shownOnce(post("/admin/users/{id}/update", reader.getId()).param("password", "1"));
        Comment comment = new Comment();
        comment.setUser(reader);
        comment.setStory(story);
        comment.setContent("Hay");
        comment.setStatus(true);
        comments.saveAndFlush(comment);
        shownOnce(post("/admin/comments/{id}/update", comment.getId()).param("content", " ").param("status", "true"));
        shownOnce(post("/admin/favorites").param("storyId", story.getId().toString()));
    }

    private void shownOnce(org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        MvcResult result = mvc.perform(request.with(csrf())).andReturn();
        String where = request.buildRequest(context.getServletContext()).getRequestURI();
        assertEquals(200, result.getResponse().getStatus(), where);
        var model = result.getModelAndView().getModel();
        assertNotNull(model.get("openModal"), where + ": form phải mở lại modal");
        String message = (String) model.get("formError");
        assertNotNull(message, where);
        String html = result.getResponse().getContentAsString();
        int count = html.split(java.util.regex.Pattern.quote(HtmlUtils.htmlEscape(message, "UTF-8")), -1).length - 1;
        assertEquals(1, count, where + ": câu lỗi \"" + message + "\" phải hiện đúng 1 lần");
    }
}
