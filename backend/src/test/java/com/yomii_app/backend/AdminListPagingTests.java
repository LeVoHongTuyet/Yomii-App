package com.yomii_app.backend;

import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.ChapterPage;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.ChapterPageRepository;
import com.yomii_app.backend.repository.ChapterRepository;
import com.yomii_app.backend.repository.StoryRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.engine.spi.EntityKey;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Q3: danh sách chương và trang ảnh trong admin không tải toàn bộ dữ liệu
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:admin_list_paging;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class AdminListPagingTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired ChapterPageRepository pages;
    @Autowired EntityManager em;
    MockMvc mvc;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test void chapterPickerCountsWithoutLoadingChapters() throws Exception {
        Story story = story("Truyện chữ", "NOVEL");
        chapter(story, 1L, null);
        chapter(story, 2L, null);
        chapter(story, 3L, LocalDateTime.now());
        reload();

        Map<String, Object> model = open("/admin/chapters");
        assertEquals(List.of(), model.get("chapters"));
        assertNull(model.get("chapterPaging"));
        assertEquals(2L, ((Map<?, ?>) model.get("chapterCounts")).get(story.getId()));
        assertEquals(0, loaded(Chapter.class).size(), "Trang chọn truyện không được tải chương nào");
    }

    @Test void nextChapterNumberIsPerStoryAndReservesTrashedNumbers() throws Exception {
        Story fresh = story("Mới", "COMIC");
        Story other = story("Khác", "NOVEL");
        chapter(other, 7L, LocalDateTime.now());
        String url = "/admin/chapters?storyId=";
        assertEquals(1L, open(url + fresh.getId()).get("createChapterNumber"));
        chapter(fresh, 1L, null);
        assertEquals(2L, open(url + fresh.getId()).get("createChapterNumber"));
        assertEquals(8L, open(url + other.getId()).get("createChapterNumber"));
    }

    @Test void storyChaptersArePagedInChapterOrder() throws Exception {
        Story story = story("Truyện dài", "NOVEL");
        for (long n = 120; n >= 1; n--) {
            chapter(story, n, null);
        }
        reload();

        Map<String, Object> first = open("/admin/chapters?storyId=" + story.getId());
        assertEquals(50, numbers(first).size());
        assertEquals(1L, numbers(first).get(0));

        Map<String, Object> second = open("/admin/chapters?storyId=" + story.getId() + "&page=1");
        assertEquals(51L, numbers(second).get(0));
        assertEquals(50, ((Map<?, ?>) second.get("deleteCounts")).size(), "Chỉ đếm dữ liệu đi kèm của chương trên trang này");

        Map<String, Object> last = open("/admin/chapters?storyId=" + story.getId() + "&page=2");
        assertEquals(20, numbers(last).size());
        assertEquals(120L, numbers(last).get(19));

        // Số trang vượt quá thì về trang cuối, số âm thì về trang đầu
        assertEquals(2, paging(open("/admin/chapters?storyId=" + story.getId() + "&page=99")).getNumber());
        assertEquals(0, paging(open("/admin/chapters?storyId=" + story.getId() + "&page=-3")).getNumber());

        String html = mvc.perform(get("/admin/chapters").param("storyId", story.getId().toString()).param("page", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Hiển thị 51–100 / 120 chương truyện"));
        assertTrue(html.contains("page=2"), "Có liên kết sang trang sau");
        assertEquals(50, java.util.regex.Pattern.compile("id=\"deleteChapter\\d+\"").matcher(html).results().count(),
                "Chỉ dựng modal cho chương của trang này");
    }

    @Test void failedEditReopensThePageHoldingTheChapter() throws Exception {
        Story story = story("Truyện dài", "NOVEL");
        Chapter target = null;
        for (long n = 1; n <= 120; n++) {
            Chapter chapter = chapter(story, n, null);
            if (n == 75) {
                target = chapter;
            }
        }
        reload();

        var result = mvc.perform(post("/admin/chapters/{id}/update", target.getId()).with(csrf())
                        .param("returnStoryId", story.getId().toString())
                        .param("storyId", story.getId().toString())
                        .param("chapterNumber", "75").param("title", " ").param("published", "false"))
                .andExpect(status().isOk()).andReturn();
        var model = result.getModelAndView().getModel();
        assertEquals("editChapter" + target.getId(), model.get("openModal"));
        assertEquals(1, paging(model).getNumber());
        assertTrue(result.getResponse().getContentAsString().contains("id=\"editChapter" + target.getId() + "\""),
                "Modal sửa của chương lỗi phải có trên trang để mở lại");
    }

    @Test void pagePickerCountsWithoutLoadingPagesOrNovelChapters() throws Exception {
        Story comic = story("Truyện tranh", "COMIC");
        Chapter one = chapter(comic, 1L, null);
        Chapter two = chapter(comic, 2L, null);
        page(one, 1, null);
        page(one, 2, null);
        page(one, 3, LocalDateTime.now());
        page(two, 1, null);
        Story novel = story("Truyện chữ", "NOVEL");
        Chapter text = chapter(novel, 1L, null);
        reload();

        Map<String, Object> model = open("/admin/pages");
        assertEquals(List.of(), model.get("pages"));
        Map<?, ?> counts = (Map<?, ?>) model.get("pageCounts");
        assertEquals(2L, counts.get(one.getId()));
        assertEquals(1L, counts.get(two.getId()));
        List<Long> chapterIds = ((List<?>) model.get("chapters")).stream().map(c -> ((Chapter) c).getId()).toList();
        assertEquals(List.of(one.getId(), two.getId()), chapterIds);
        assertEquals(0, loaded(ChapterPage.class).size(), "Trang chọn chương không được tải ảnh nào");
        assertFalse(loaded(Chapter.class).contains(text.getId()), "Không tải chương truyện chữ");

        Map<String, Object> selected = open("/admin/pages?chapterId=" + one.getId());
        assertEquals(2, ((List<?>) selected.get("pages")).size());
        assertEquals(2L, ((Map<?, ?>) selected.get("pageCounts")).get(one.getId()));
    }

    private Map<String, Object> open(String url) throws Exception {
        em.clear();
        return mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getModelAndView().getModel();
    }

    private static Page<?> paging(Map<String, Object> model) {
        return (Page<?>) model.get("chapterPaging");
    }

    private static List<Long> numbers(Map<String, Object> model) {
        return ((List<?>) model.get("chapters")).stream().map(c -> ((Chapter) c).getChapterNumber()).toList();
    }

    private List<Object> loaded(Class<?> type) {
        return em.unwrap(org.hibernate.Session.class).getStatistics().getEntityKeys().stream()
                .map(EntityKey.class::cast)
                .filter(key -> key.getEntityName().equals(type.getName()))
                .map(key -> (Object) key.getIdentifier()).toList();
    }

    private void reload() {
        em.flush();
        em.clear();
    }

    private Story story(String title, String type) {
        Story story = new Story();
        story.setTitle(title);
        story.setType(type);
        return stories.saveAndFlush(story);
    }

    private Chapter chapter(Story story, Long number, LocalDateTime deletedAt) {
        Chapter chapter = new Chapter();
        chapter.setStory(story);
        chapter.setTitle("Chương " + number);
        chapter.setChapterNumber(number);
        chapter.setPublished(false);
        chapter.setContent("NOVEL".equals(story.getType()) ? "Nội dung dài " + number : null);
        chapter.setDeletedAt(deletedAt);
        return chapters.saveAndFlush(chapter);
    }

    private void page(Chapter chapter, int number, LocalDateTime deletedAt) {
        ChapterPage page = new ChapterPage();
        page.setChapter(chapter);
        page.setPageNumber(number);
        page.setImageUrl("/uploads/pages/" + chapter.getId() + "-" + number + ".png");
        page.setDeletedAt(deletedAt);
        pages.saveAndFlush(page);
    }
}
