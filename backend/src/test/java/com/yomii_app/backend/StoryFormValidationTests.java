package com.yomii_app.backend;

import com.yomii_app.backend.controller.StoryController;
import com.yomii_app.backend.dto.request.*;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StoryFormValidationTests {
    @TempDir Path uploads;
    private StoryRepository repository;
    private StoryService service;
    private MockMvc mvc;
    private CategoryRepository categories;
    private Category action;
    private Category adventure;

    @BeforeEach void setUp() {
        repository = mock(StoryRepository.class);
        when(repository.findByDeletedAtIsNull(any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(org.springframework.data.domain.Page.empty());
        when(repository.save(any(Story.class))).thenAnswer(call -> {
            Story saved = call.getArgument(0);
            if (saved.getId() == null) saved.setId(42L);
            return saved;
        });
        service = new StoryService();
        ReflectionTestUtils.setField(service, "storyRepository", repository);
        ReflectionTestUtils.setField(service, "chapterRepository", mock(com.yomii_app.backend.repository.ChapterRepository.class));
        ReflectionTestUtils.setField(service, "chapterPageRepository", mock(com.yomii_app.backend.repository.ChapterPageRepository.class));
        ReflectionTestUtils.setField(service, "favoriteRepository", mock(com.yomii_app.backend.repository.FavoriteRepository.class));
        ReflectionTestUtils.setField(service, "commentRepository", mock(com.yomii_app.backend.repository.CommentRepository.class));
        ReflectionTestUtils.setField(service, "readingHistoryRepository", mock(com.yomii_app.backend.repository.ReadingHistoryRepository.class));
        categories = mock(CategoryRepository.class);
        action = new Category(); action.setId(11L); action.setName("Hành động"); action.setStatus(true);
        adventure = new Category(); adventure.setId(12L); adventure.setName("Phiêu lưu"); adventure.setStatus(true);
        when(categories.findByDeletedAtIsNullAndStatusTrueOrderByNameAsc()).thenReturn(List.of(action, adventure));
        when(categories.findAllById(any())).thenAnswer(call -> {
            Iterable<Long> ids = call.getArgument(0);
            List<Category> found = new ArrayList<>();
            for (Long id : ids) {
                if (Long.valueOf(11L).equals(id)) found.add(action);
                if (Long.valueOf(12L).equals(id)) found.add(adventure);
            }
            return found;
        });
        ReflectionTestUtils.setField(service, "categoryRepository", categories);
        var files = new FileUploadService();
        ReflectionTestUtils.setField(files, "uploadDir", uploads.toString());
        var controller = new StoryController();
        ReflectionTestUtils.setField(controller, "storyService", service);
        ReflectionTestUtils.setField(controller, "fileUploadService", files);
        var templates = new ClassLoaderTemplateResolver();
        templates.setPrefix("templates/");
        templates.setSuffix(".html");
        templates.setTemplateMode("HTML");
        templates.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(templates);
        var views = new ThymeleafViewResolver();
        views.setTemplateEngine(engine);
        views.setCharacterEncoding("UTF-8");
        mvc = MockMvcBuilders.standaloneSetup(controller).setViewResolvers(views).build();
    }

    @Test void validatesRequiredValuesAndLengthBoundaries() {
        assertDoesNotThrow(() -> service.validateStory("A".repeat(200), "B".repeat(150),
                "C".repeat(255), "Đang cập nhật", false, 0L));
        assertDoesNotThrow(() -> service.validateStory("A", null, null, "Hoàn thành", true, null));
        for (String title : Arrays.asList(null, "", "   ", "\t\n", "A".repeat(201))) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.validateStory(title, null, null, "Đang cập nhật", true, 0L));
        }
        assertThrows(IllegalArgumentException.class, () -> service.validateStory("A", "B".repeat(151), null, "Đang cập nhật", true, 0L));
        assertThrows(IllegalArgumentException.class, () -> service.validateStory("A", null, "C".repeat(256), "Đang cập nhật", true, 0L));
        assertThrows(IllegalArgumentException.class, () -> service.validateStory("A", null, null, "Invalid", true, 0L));
        assertThrows(IllegalArgumentException.class, () -> service.validateStory("A", null, null, "Đang cập nhật", null, 0L));
        assertThrows(IllegalArgumentException.class, () -> service.validateStory("A", null, null, "Đang cập nhật", true, -1L));
    }

    @Test void invalidCreatePreservesInputAndDoesNotUploadTheChosenCover() throws Exception {
        var picture = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(picture, "png", bytes);
        String html = mvc.perform(multipart("/admin/stories")
                        .file(new MockMultipartFile("coverFile", "cover.png", "image/png", bytes.toByteArray()))
                        .param("title", "   ").param("authorName", "Tác giả mới")
                        .param("description", "Giữ mô tả").param("status", "Hoàn thành")
                        .param("published", "false").param("viewCount", "7").param("categoryIds", "12"))
                .andExpect(status().isOk()).andExpect(model().attribute("openModal", "createStory"))
                .andExpect(model().attributeExists("formError"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("value=\"Tác giả mới\""));
        assertTrue(html.contains("Giữ mô tả"));
        assertTrue(html.contains("Vui lòng chọn lại ảnh bìa"));
        assertTrue(html.contains("data-open-modal=\"createStory\""));
        assertTrue(html.matches("(?s).*id=\"createStoryCategories-12\"[^>]*checked.*"));
        verify(repository, never()).save(any());
        try (var paths = Files.walk(uploads)) { assertEquals(0, paths.filter(Files::isRegularFile).count()); }
    }

    @Test void invalidUpdateReopensOnlyItsModalAndDoesNotChangeStoredStory() throws Exception {
        Story original = story(1L, "Tên cũ");
        Story other = story(2L, "Truyện khác");
        when(repository.findById(1L)).thenReturn(Optional.of(original));
        when(repository.findByDeletedAtIsNull()).thenReturn(List.of(original, other));
        // Báo lỗi thì danh sách được dựng lại theo trang (Q7)
        when(repository.findByDeletedAtIsNull(any(org.springframework.data.domain.Pageable.class)))
                .thenAnswer(call -> new org.springframework.data.domain.PageImpl<>(List.of(original, other), call.getArgument(0), 2));
        String html = mvc.perform(post("/admin/stories/1/update")
                        .param("title", "Tên mới").param("authorName", "A".repeat(151))
                        .param("description", "Mô tả mới").param("status", "Hoàn thành")
                        .param("published", "false").param("viewCount", "12").param("categoryIds", "12"))
                .andExpect(status().isOk()).andExpect(model().attribute("openModal", "editStory1"))
                .andExpect(model().attribute("editStoryId", 1L))
                .andReturn().getResponse().getContentAsString();
        String firstModal = html.substring(html.indexOf("id=\"editStory1\""), html.indexOf("id=\"editStory2\""));
        assertTrue(firstModal.contains("value=\"Tên mới\""));
        assertTrue(firstModal.contains("Mô tả mới"));
        assertTrue(firstModal.contains("value=\"12\""));
        assertTrue(firstModal.matches("(?s).*id=\"editStoryCategories1-12\"[^>]*checked.*"));
        assertEquals(Set.of(11L), original.getCategoryIds());
        assertTrue(html.contains("data-open-modal=\"editStory1\""));
        assertEquals("Tên cũ", original.getTitle());
        assertEquals("Tác giả cũ", original.getAuthorName());
        verify(repository, never()).save(any());
    }

    @Test void malformedNumbersAndInvalidChoicesReturnFormErrorsInsteadOfErrorPages() throws Exception {
        for (String number : List.of("abc", "1.5", "-1", "9223372036854775808")) {
            mvc.perform(post("/admin/stories").param("title", "Truyện")
                            .param("status", "Đang cập nhật").param("published", "true").param("viewCount", number))
                    .andExpect(status().isOk()).andExpect(model().attribute("openModal", "createStory"))
                    .andExpect(model().attribute("formError", "Lượt xem phải là số nguyên từ 0 trở lên."));
        }
        mvc.perform(post("/admin/stories").param("title", "Truyện")
                        .param("status", "Đang cập nhật").param("published", "invalid"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"));
        mvc.perform(post("/admin/stories").param("title", "Truyện")
                        .param("status", "unexpected").param("published", "false"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"));
        verify(repository, never()).save(any());
    }

    @Test void validCreateTrimsNamesAndDefaultsOptionalViewCountToZero() throws Exception {
        mvc.perform(post("/admin/stories").param("title", "  Truyện mới  ")
                        .param("authorName", "  Tác giả  ").param("description", "Giới thiệu")
                        .param("status", "Đang cập nhật").param("published", "false").param("categoryIds", "11", "12"))
                .andExpect(redirectedUrl("/admin/chapters?storyId=42"))
                .andExpect(flash().attribute("openModal", "createChapter"))
                .andExpect(flash().attributeExists("successMessage"));
        var saved = ArgumentCaptor.forClass(Story.class);
        verify(repository).save(saved.capture());
        assertEquals("Truyện mới", saved.getValue().getTitle());
        assertEquals("Tác giả", saved.getValue().getAuthorName());
        assertEquals(0L, saved.getValue().getViewCount());
        assertFalse(saved.getValue().getPublished());
        assertEquals(Set.of(11L, 12L), saved.getValue().getCategoryIds());
    }

    @Test void validUpdateWithoutCoverOrViewCountPreservesTheirExistingValues() throws Exception {
        Story original = story(1L, "Tên cũ");
        when(repository.findById(1L)).thenReturn(Optional.of(original));
        mvc.perform(post("/admin/stories/1/update").param("title", "Tên mới")
                        .param("status", "Hoàn thành").param("published", "true").param("categoryIds", "12"))
                .andExpect(redirectedUrl("/admin/stories"));
        assertEquals("Tên mới", original.getTitle());
        assertEquals("/uploads/covers/old.png", original.getCoverImage());
        assertEquals(10L, original.getViewCount());
        assertEquals(Set.of(12L), original.getCategoryIds());
    }

    @Test void missingUnknownAndMalformedCategoriesReturnFormErrors() throws Exception {
        mvc.perform(post("/admin/stories").param("title", "Truyện")
                        .param("status", "Đang cập nhật").param("published", "true"))
                .andExpect(status().isOk()).andExpect(model().attribute("formError", "Vui lòng chọn ít nhất một thể loại."));
        for (String id : List.of("999", "-1", "abc")) {
            mvc.perform(post("/admin/stories").param("title", "Truyện")
                            .param("status", "Đang cập nhật").param("published", "true").param("categoryIds", id))
                    .andExpect(status().isOk()).andExpect(model().attribute("openModal", "createStory"))
                    .andExpect(model().attributeExists("formError"));
        }
        verify(repository, never()).save(any());
    }

    @Test void inactiveCategoriesCannotBeNewlyAssignedButExistingAssignmentsCanBeRetained() {
        action.setStatus(false);
        adventure.setDeletedAt(java.time.LocalDateTime.now());
        assertThrows(IllegalArgumentException.class, () -> service.validateCategories(Set.of(11L), Set.of()));
        assertThrows(IllegalArgumentException.class, () -> service.validateCategories(Set.of(12L), Set.of()));
        assertEquals(Set.of(action), service.validateCategories(Set.of(11L), Set.of(11L)));
        assertEquals(Set.of(adventure), service.validateCategories(Set.of(12L), Set.of(12L)));
    }

    @Test void listAndEditDisplaySavedCategoriesAndAllowSearching() throws Exception {
        Story original = story(1L, "Truyện có thể loại");
        when(repository.findByDeletedAtIsNull()).thenReturn(List.of(original));
        when(repository.findByDeletedAtIsNull(any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(original)));
        String html = mvc.perform(get("/admin/stories")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Hành động"));
        assertTrue(html.contains("Phiêu lưu"));
        assertTrue(html.contains("data-category-search"));
        assertTrue(html.matches("(?s).*id=\"editStoryCategories1-11\"[^>]*checked.*"));
    }

    private Story story(Long id, String title) {
        Story story = new Story();
        story.setId(id);
        story.setTitle(title);
        story.setAuthorName("Tác giả cũ");
        story.setDescription("Mô tả cũ");
        story.setStatus("Đang cập nhật");
        story.setPublished(true);
        story.setCoverImage("/uploads/covers/old.png");
        story.setViewCount(10L);
        story.setCategories(new LinkedHashSet<>(Set.of(action)));
        return story;
    }
    @Test void standaloneNovelGoesToReadingPageAndNewStoryDefaultsToDraft() throws Exception {
        mvc.perform(get("/admin/stories"))
                .andExpect(model().attribute("createForm", org.hamcrest.Matchers.hasProperty("published", org.hamcrest.Matchers.is(false))));
        mvc.perform(post("/admin/stories").param("title", "Truyện liền mạch")
                        .param("status", "Đang cập nhật").param("published", "false")
                        .param("type", "NOVEL").param("hasChapters", "false").param("categoryIds", "11"))
                .andExpect(redirectedUrlPattern("/admin/chapters?storyId=*"))
                .andExpect(flash().attributeExists("successMessage"))
                .andExpect(flash().attributeCount(1));
    }
    @Test void searchByTitleTrimsKeywordAndRendersMatchingStories() throws Exception {
        Story matching = story(77L, "Mùa hạ");
        when(repository.findByDeletedAtIsNullAndTitleContainingIgnoreCase(eq("mùa"), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(matching)));
        String html = mvc.perform(get("/admin/stories").param("keyword", "  mùa  "))
                .andExpect(status().isOk()).andExpect(model().attribute("keyword", "mùa"))
                .andExpect(model().attribute("stories", List.of(matching)))
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Mùa hạ"));
        assertTrue(html.contains("Xóa lọc"));
        verify(repository).findByDeletedAtIsNullAndTitleContainingIgnoreCase(eq("mùa"), any(org.springframework.data.domain.Pageable.class));
    }

    @Test void blankSearchShowsAllAndMissingTitleShowsEmptyResult() throws Exception {
        mvc.perform(get("/admin/stories").param("keyword", "   "))
                .andExpect(status().isOk()).andExpect(model().attribute("keyword", ""));
        verify(repository).findByDeletedAtIsNull(any(org.springframework.data.domain.Pageable.class));
        verify(repository, never()).findByDeletedAtIsNullAndTitleContainingIgnoreCase(anyString(), any(org.springframework.data.domain.Pageable.class));
        when(repository.findByDeletedAtIsNullAndTitleContainingIgnoreCase(eq("không có"), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(org.springframework.data.domain.Page.empty());
        String html = mvc.perform(get("/admin/stories").param("keyword", "không có"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Không tìm thấy truyện phù hợp."));
    }
    @Test void paginationKeepsKeywordAndShowsOnlyRequestedPage() throws Exception {
        Story matching = story(77L, "Trang hai");
        when(repository.findByDeletedAtIsNullAndTitleContainingIgnoreCase(eq("trang"), any(org.springframework.data.domain.Pageable.class)))
                .thenAnswer(call -> new org.springframework.data.domain.PageImpl<>(List.of(matching), call.getArgument(1), 21));
        String html = mvc.perform(get("/admin/stories").param("keyword", "trang").param("page", "1"))
                .andExpect(status().isOk()).andExpect(model().attribute("stories", List.of(matching)))
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Hiển thị 11–11 / 21 truyện"));
        assertTrue(html.contains("keyword=trang&amp;page=2"));
        var pageable = ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(repository).findByDeletedAtIsNullAndTitleContainingIgnoreCase(eq("trang"), pageable.capture());
        assertEquals(1, pageable.getValue().getPageNumber()); assertEquals(10, pageable.getValue().getPageSize());
    }
}
