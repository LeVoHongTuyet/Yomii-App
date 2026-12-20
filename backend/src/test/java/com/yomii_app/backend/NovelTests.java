package com.yomii_app.backend;

import com.yomii_app.backend.controller.ChapterController;
import com.yomii_app.backend.controller.StoryController;
import com.yomii_app.backend.dto.request.ChapterCreationRequest;
import com.yomii_app.backend.dto.request.ChapterUpdateRequest;
import com.yomii_app.backend.dto.request.StoryCreationRequest;
import com.yomii_app.backend.dto.request.StoryUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.service.ChapterPageService;
import com.yomii_app.backend.service.ChapterService;
import com.yomii_app.backend.service.StoryService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:novels;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class NovelTests {
    @Autowired StoryService stories;
    @Autowired ChapterService chapters;
    @Autowired ChapterPageService pages;
    @Autowired CategoryRepository categories;
    @Autowired EntityManager entityManager;

    private StoryCreationRequest request(boolean hasChapters, String content) {
        Category category = new Category();
        category.setName("Văn học");
        category.setStatus(true);
        categories.saveAndFlush(category);
        var request = new StoryCreationRequest();
        request.setTitle("Tiểu thuyết thử");
        request.setStatus("Đang cập nhật");
        request.setPublished(true);
        request.setType("NOVEL");
        request.setHasChapters(hasChapters);
        request.setContent(content);
        request.setCategoryIds(Set.of(category.getId()));
        return request;
    }

    private ChapterCreationRequest chapter(Long storyId, String content) {
        var request = new ChapterCreationRequest();
        request.setStoryId(storyId);
        request.setTitle("Chương đầu");
        request.setChapterNumber(1L);
        request.setPublished(true);
        request.setContent(content);
        return request;
    }

    private StoryUpdateRequest update(Story story) {
        var request = new StoryUpdateRequest();
        request.setTitle(story.getTitle());
        request.setStatus(story.getStatus());
        request.setPublished(story.getPublished());
        request.setCategoryIds(story.getCategoryIds());
        request.setType(story.getType());
        request.setHasChapters(story.getHasChapters());
        request.setContent(story.getContent());
        return request;
    }

    @Test void standaloneNovelStoresAndUpdatesLongUnicodeTextWithoutChapters() {
        String text = "Ngày xưa… <script>chỉ là chữ</script>\n\n".repeat(4000);
        Long id = stories.createStory(request(false, text)).getId();
        entityManager.flush(); entityManager.clear();
        Story saved = stories.getStory(id);
        assertNull(saved.getContent());
        var single = chapters.getChapters(id).getFirst();
        assertEquals(text, single.getContent());
        assertEquals(1, chapters.getChapters(id).size());
        var update = update(saved);
        update.setContent(text + "\nKết thúc.");
        stories.updateStory(id, update);
        entityManager.flush(); entityManager.clear();
        assertEquals(text + "\nKết thúc.", chapters.getChapters(id).getFirst().getContent());
        // Sửa thông tin truyện không làm mất nội dung đã viết
        var info = update(stories.getStory(id));
        stories.updateStory(id, info);
        assertEquals(text + "\nKết thúc.", chapters.getChapters(id).getFirst().getContent());
        assertThrows(IllegalArgumentException.class, () -> chapters.createChapter(chapter(id, "Chữ")));
    }

    @Test void completedStoryNeedsConfirmationBeforeAddingChapterAndKeepsItsStatus() {
        var completed = request(true, null);
        completed.setStatus("Hoàn thành");
        Long id = stories.createStory(completed).getId();
        var chapter = chapter(id, "Chương bổ sung");
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> chapters.createChapter(chapter));
        assertTrue(error.getMessage().contains("đã hoàn thành"));
        chapter.setConfirmCompleted(true);
        assertNotNull(chapters.createChapter(chapter).getId());
        entityManager.flush(); entityManager.clear();
        assertEquals("Hoàn thành", stories.getStory(id).getStatus());

        var next = chapter(id, "Chương mới");
        next.setChapterNumber(2L);
        next.setConfirmCompleted(true);
        next.setReopenStory(true);
        chapters.createChapter(next);
        entityManager.flush(); entityManager.clear();
        assertEquals("Đang cập nhật", stories.getStory(id).getStatus());
    }

    @Test void chapteredNovelStoresTextInChapterAndRejectsImageUploads() {
        Long id = stories.createStory(request(true, null)).getId();
        String text = "Nội dung chương\n".repeat(6000);
        Long chapterId = chapters.createChapter(chapter(id, text)).getId();
        entityManager.flush(); entityManager.clear();
        assertNull(stories.getStory(id).getContent());
        assertEquals(text, chapters.getChapter(chapterId).getContent());
        var update = new ChapterUpdateRequest();
        update.setStoryId(id); update.setTitle("Chương sửa");
        update.setChapterNumber(1L); update.setPublished(true); update.setContent(text + "Mới");
        chapters.updateChapter(chapterId, update);
        entityManager.flush(); entityManager.clear();
        assertEquals(text + "Mới", chapters.getChapter(chapterId).getContent());
        var error = assertThrows(IllegalArgumentException.class,
                () -> pages.createChapterPages(id, chapterId, List.of()));
        assertTrue(error.getMessage().contains("không tải trang ảnh"));
    }

    @Test void oneShotPublishesAtOnceButPublishedChaptersNeedContent() {
        var request = request(false, "  \n ");
        // Truyện 1 tập đăng được ngay, nội dung nhập sau ở trang đọc
        assertNotNull(stories.createStory(request).getId());
        Long id = stories.createStory(request(true, null)).getId();
        var chapter = chapter(id, "\n ");
        assertThrows(IllegalArgumentException.class, () -> chapters.createChapter(chapter));
        chapter.setPublished(false);
        assertNotNull(chapters.createChapter(chapter).getId());
    }

    @Test void formatChangesCannotOrphanExistingTextOrChaptersIncludingTrash() {
        Story standalone = stories.createStory(request(false, "Nội dung toàn truyện"));
        var update = update(standalone); update.setHasChapters(true);
        assertThrows(IllegalArgumentException.class, () -> stories.updateStory(standalone.getId(), update));
        assertEquals("Nội dung toàn truyện", chapters.getChapters(standalone.getId()).getFirst().getContent());
        Story novel = stories.createStory(request(true, null));
        Long chapterId = chapters.createChapter(chapter(novel.getId(), "Nội dung chương")).getId();
        chapters.deleteChapter(chapterId);
        var change = update(novel); change.setType("COMIC");
        assertThrows(IllegalArgumentException.class, () -> stories.updateStory(novel.getId(), change));
        assertEquals("NOVEL", novel.getType());
    }

    @Test void oldStoriesRemainComicsAndComicsKeepUsingImageChapters() {
        Story legacy = new Story(); legacy.setType(null); legacy.setHasChapters(null);
        assertEquals("COMIC", legacy.getType()); assertTrue(legacy.getHasChapters());
        var request = request(true, null); request.setType("COMIC");
        Story comic = stories.createStory(request);
        assertNotNull(chapters.createChapter(chapter(comic.getId(), null)).getId());
        // Truyện tranh 1 tập có sẵn một chương để tải ảnh, không thêm hay xóa chương được
        request.setHasChapters(false);
        Long oneShot = stories.createStory(request).getId();
        Long only = chapters.getChapters(oneShot).getFirst().getId();
        assertThrows(IllegalArgumentException.class, () -> chapters.createChapter(chapter(oneShot, null)));
        assertThrows(IllegalStateException.class, () -> chapters.deleteChapter(only));
        stories.deleteStory(oneShot);
        stories.deleteForceStory(oneShot);
        entityManager.flush();
        assertThrows(IllegalArgumentException.class, () -> stories.getStory(oneShot));
    }

    @Test void chapterNumbersAreUniqueWithinStoryIncludingTrash() {
        Long story = stories.createStory(request(true, null)).getId();
        var five = chapter(story, "Nội dung"); five.setChapterNumber(5L);
        Long first = chapters.createChapter(five).getId();
        assertThrows(IllegalArgumentException.class, () -> chapters.createChapter(five));
        var edit = new ChapterUpdateRequest();
        edit.setStoryId(story); edit.setTitle("Sửa chương 5");
        edit.setChapterNumber(5L); edit.setPublished(true); edit.setContent("Mới");
        assertEquals(first, chapters.updateChapter(first, edit).getId());
        Long second = chapters.createChapter(chapter(story, "Chương khác")).getId();
        assertThrows(IllegalArgumentException.class, () -> chapters.updateChapter(second, edit));
        assertEquals(1L, chapters.getChapter(second).getChapterNumber());
        chapters.deleteChapter(first);
        assertThrows(IllegalArgumentException.class, () -> chapters.createChapter(five));
        chapters.restoreChapter(first);
        assertNull(chapters.getChapter(first).getDeletedAt());
        Long otherStory = stories.createStory(request(true, null)).getId();
        five.setStoryId(otherStory);
        assertNotNull(chapters.createChapter(five).getId());
        edit.setStoryId(otherStory);
        assertThrows(IllegalArgumentException.class, () -> chapters.updateChapter(second, edit));
    }

    private MockMvc mvc(Object controller) {
        var templates = new ClassLoaderTemplateResolver();
        templates.setPrefix("templates/"); templates.setSuffix(".html");
        templates.setTemplateMode("HTML"); templates.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(templates);
        var views = new ThymeleafViewResolver(); views.setTemplateEngine(engine);
        views.setCharacterEncoding("UTF-8");
        return MockMvcBuilders.standaloneSetup(controller).setViewResolvers(views).build();
    }

    @Test void adminFormsRenderSavedTextEscapedAndPreserveInvalidInput() throws Exception {
        Story novel = stories.createStory(request(false, "Dòng 1\n<script>alert(1)</script>"));
        var controller = new StoryController();
        ReflectionTestUtils.setField(controller, "storyService", stories);
        MockMvc mvc = mvc(controller);
        String html = mvc.perform(get("/admin/stories")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Truyện chữ") && html.contains("Truyện ngắn · 1 tập"));
        String failed = mvc.perform(post("/admin/stories/" + novel.getId() + "/update")
                        .param("title", " ").param("status", "Đang cập nhật").param("published", "false")
                        .param("type", "NOVEL").param("hasChapters", "false").param("content", "Giữ lại chữ\nDòng 2")
                        .param("categoryIds", novel.getCategoryIds().iterator().next().toString()))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"))
                .andReturn().getResponse().getContentAsString();

        Story chaptered = stories.createStory(request(true, null));
        chapters.createChapter(chapter(chaptered.getId(), "Đoạn đầu\nĐoạn sau"));
        var chapterController = new ChapterController();
        ReflectionTestUtils.setField(chapterController, "storyService", stories);
        ReflectionTestUtils.setField(chapterController, "chapterService", chapters);
        // Form sửa chương chỉ dựng khi đã chọn truyện (Q3)
        String chapterHtml = mvc(chapterController).perform(get("/admin/chapters").param("storyId", chaptered.getId().toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(chapterHtml.contains("data-story-type=\"NOVEL\""));
        assertTrue(chapterHtml.contains("Đoạn đầu\nĐoạn sau"));
        chapterHtml = mvc(chapterController).perform(get("/admin/chapters").param("storyId", novel.getId().toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // Nội dung 1 tập hiển thị ở trang đọc và được escape
        assertTrue(chapterHtml.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(chapterHtml.contains("<script>alert(1)</script>"));
    }
}
