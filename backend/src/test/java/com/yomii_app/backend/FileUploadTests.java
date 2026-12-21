package com.yomii_app.backend;

import com.yomii_app.backend.config.WebConfig;
import com.yomii_app.backend.controller.ChapterPageController;
import com.yomii_app.backend.controller.StoryController;
import com.yomii_app.backend.dto.request.*;
import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.*;
import org.springframework.test.context.support.TestPropertySourceUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.*;
import java.util.*;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FileUploadTests {
    @TempDir Path uploadDirectory;
    private AnnotationConfigWebApplicationContext context;
    private FileUploadService uploads;
    private StoryService stories;
    private ChapterPageService pages;
    private MockMvc mvc;

    @TestConfiguration
    @EnableWebMvc
    static class TestConfig {
        @Bean ThymeleafViewResolver viewResolver() {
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
            return views;
        }
    }

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context,
                "app.upload-dir=" + uploadDirectory.toString().replace('\\', '/'));
        context.addBeanFactoryPostProcessor(factory -> {
            factory.registerSingleton("storyService", mock(StoryService.class));
            factory.registerSingleton("chapterPageService", mock(ChapterPageService.class));
            factory.registerSingleton("chapterService", mock(ChapterService.class));
        });
        context.register(TestConfig.class, WebConfig.class, FileUploadService.class,
                StoryController.class, ChapterPageController.class);
        context.refresh();
        uploads = context.getBean(FileUploadService.class);
        stories = context.getBean(StoryService.class);
        when(stories.getStoryPage(anyString(), anyInt())).thenAnswer(call -> new org.springframework.data.domain.PageImpl<>(stories.getStories()));
        pages = context.getBean(ChapterPageService.class);
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterEach
    void closeContext() { context.close(); }

    private byte[] image(String format) throws Exception {
        var image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        var output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, format, output));
        return output.toByteArray();
    }

    @Test
    void readsLocalChapterPageDimensionsWithoutFollowingRemoteUrls() throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(12, 48, BufferedImage.TYPE_INT_RGB), "png", output);
        String path = uploads.saveImage(new MockMultipartFile("file", output.toByteArray()), "pages");
        assertEquals(new FileUploadService.ImageDimensions(12, 48), uploads.chapterPageDimensions(path));
        assertNull(uploads.chapterPageDimensions("https://example.invalid" + path));
        uploads.deleteImage(path);
        assertNull(uploads.chapterPageDimensions(path));
    }

    @Test
    void storesOriginalImageWithGeneratedNameAndDetectedExtension() throws Exception {
        byte[] bytes = image("png");
        var file = new MockMultipartFile("coverFile", "../../picture.html", "text/html", bytes);
        String first = uploads.saveImage(file, "covers");
        String second = uploads.saveImage(file, "covers");
        assertTrue(first.matches("/uploads/covers/[a-f0-9-]+\\.png"));
        assertNotEquals(first, second);
        assertArrayEquals(bytes, Files.readAllBytes(uploadDirectory.resolve(first.substring(9))));
        assertTrue(uploads.saveImage(new MockMultipartFile("file", image("jpg")), "pages").endsWith(".jpg"));
    }

    @Test
    void rejectsMissingFakeCorruptUnsupportedAndOversizedFiles() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> uploads.saveImage(null, "covers"));
        assertThrows(IllegalArgumentException.class, () -> uploads.saveImage(new MockMultipartFile("file", new byte[0]), "covers"));
        assertThrows(IllegalArgumentException.class, () -> uploads.saveImage(new MockMultipartFile("file", "fake.jpg", "image/jpeg", "not an image".getBytes()), "covers"));
        assertThrows(IllegalArgumentException.class, () -> uploads.saveImage(new MockMultipartFile("file", Arrays.copyOf(image("png"), 20)), "pages"));
        assertThrows(IllegalArgumentException.class, () -> uploads.saveImage(new MockMultipartFile("file", image("gif")), "covers"));
        assertThrows(IllegalArgumentException.class, () -> uploads.saveImage(new MockMultipartFile("file", new byte[5 * 1024 * 1024 + 1]), "pages"));
        assertThrows(IllegalArgumentException.class, () -> uploads.saveImage(new MockMultipartFile("file", image("png")), "../outside"));
        try (var files = Files.list(uploadDirectory)) { assertEquals(0, files.count()); }
    }

    @Test
    void coverUploadIsStoredAndServedWithApplicationContextPath() throws Exception {
        byte[] bytes = image("png");
        Story created = new Story(); created.setId(42L); created.setTitle("Truyện mới");
        when(stories.createStory(any())).thenReturn(created);
        mvc.perform(multipart("/admin/stories")
                        .file(new MockMultipartFile("coverFile", "cover.png", "image/png", bytes))
                        .param("title", "Truyện mới").param("published", "true"))
                .andExpect(redirectedUrl("/admin/chapters?storyId=42"))
                .andExpect(flash().attribute("openModal", "createChapter"));
        var request = ArgumentCaptor.forClass(StoryCreationRequest.class);
        verify(stories).createStory(request.capture());
        String imagePath = request.getValue().getCoverImage();
        assertTrue(imagePath.startsWith("/uploads/covers/"));
        mvc.perform(get("/yomiiapp" + imagePath).contextPath("/yomiiapp"))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(bytes));
        var story = new Story();
        story.setId(1L);
        story.setTitle("Truyện mới");
        story.setCoverImage(imagePath);
        when(stories.getStories()).thenReturn(List.of(story));
        mvc.perform(get("/yomiiapp/admin/stories").contextPath("/yomiiapp"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("src=\"/yomiiapp" + imagePath + "\"")))
                .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")))
                .andExpect(content().string(containsString("name=\"coverFile\"")));
    }

    @Test
    void updatesWithoutNewFilePreserveExistingImagePaths() throws Exception {
        var story = new Story();
        story.setCoverImage("/uploads/covers/old.png");
        when(stories.getStory(1L)).thenReturn(story);
        mvc.perform(post("/admin/stories/1/update").param("title", "Tên mới"))
                .andExpect(redirectedUrl("/admin/stories"));
        var storyRequest = ArgumentCaptor.forClass(StoryUpdateRequest.class);
        verify(stories).updateStory(eq(1L), storyRequest.capture());
        assertEquals(story.getCoverImage(), storyRequest.getValue().getCoverImage());
        var page = new ChapterPage();
        page.setImageUrl("/uploads/pages/old.png");
        var chapter = new Chapter();
        chapter.setId(1L);
        page.setChapter(chapter);
        when(pages.getChapterPage(2L)).thenReturn(page);
        mvc.perform(post("/admin/pages/2/update").param("chapterId", "1").param("pageNumber", "2"))
                .andExpect(redirectedUrl("/admin/pages?chapterId=1"));
        var pageRequest = ArgumentCaptor.forClass(ChapterPageUpdateRequest.class);
        verify(pages).updateChapterPage(eq(2L), pageRequest.capture());
        assertEquals(page.getImageUrl(), pageRequest.getValue().getImageUrl());
    }

    @Test
    void pageCreationRequiresAFileAndShowsValidationError() throws Exception {
        doThrow(new IllegalArgumentException("Vui lòng chọn ảnh."))
                .when(pages).createChapterPages(eq(1L), eq(1L), isNull());
        mvc.perform(post("/admin/pages").param("storyId", "1").param("chapterId", "1").param("pageNumber", "1")
                        .param("imageUrl", "https://example.com/ignored.png"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Vui lòng chọn ảnh.")));
        verify(pages, never()).createChapterPage(any());
        mvc.perform(multipart("/admin/stories")
                        .file(new MockMultipartFile("coverFile", "fake.jpg", "image/jpeg", "fake".getBytes())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chỉ được chọn ảnh JPG hoặc PNG.")));
        verify(stories, never()).createStory(any());
    }

    @Test
    void batchFormPassesFilesInOrderAndReplacementKeepsExistingChapter() throws Exception {
        mvc.perform(multipart("/admin/pages")
                        .file(new MockMultipartFile("pageFiles", "2.png", "image/png", image("png")))
                        .file(new MockMultipartFile("pageFiles", "1.png", "image/png", image("png")))
                        .param("storyId", "1").param("chapterId", "1"))
                .andExpect(redirectedUrl("/admin/pages?chapterId=1"));
        verify(pages).createChapterPages(eq(1L), eq(1L), argThat(files -> files.size() == 2
                && files.get(0).getOriginalFilename().equals("2.png")
                && files.get(1).getOriginalFilename().equals("1.png")));
        String oldImage = uploads.saveImage(new MockMultipartFile("file", image("png")), "pages");
        var chapter = new Chapter();
        chapter.setId(1L);
        var page = new ChapterPage();
        page.setId(2L);
        page.setChapter(chapter);
        page.setImageUrl(oldImage);
        when(pages.getChapterPage(2L)).thenReturn(page);
        mvc.perform(multipart("/admin/pages/2/update")
                        .file(new MockMultipartFile("pageFile", "new.jpg", "image/jpeg", image("jpg"))))
                .andExpect(redirectedUrl("/admin/pages?chapterId=1"));
        var update = ArgumentCaptor.forClass(ChapterPageUpdateRequest.class);
        verify(pages).updateChapterPage(eq(2L), update.capture());
        assertNotEquals(oldImage, update.getValue().getImageUrl());
        assertTrue(Files.exists(uploadDirectory.resolve(oldImage.substring(9))));
    }

    @Test
    void pageFormsShowStoryAndChapterContextWithoutManualPageNumbers() throws Exception {
        var story = new Story();
        story.setId(1L);
        story.setTitle("Truyện đúng");
        var chapter = new Chapter();
        chapter.setId(7L);
        chapter.setStory(story);
        chapter.setChapterNumber(7L);
        chapter.setTitle("Chương đã chọn");
        when(stories.getStories()).thenReturn(List.of(story));
        var chapterService = context.getBean(ChapterService.class);
        when(chapterService.getComicChapters()).thenReturn(List.of(chapter));
        when(chapterService.getChapter(7L)).thenReturn(chapter);
        when(pages.getNextPageNumber(7L)).thenReturn(21);
        String generic = mvc.perform(get("/admin/pages")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(generic.contains("id=\"uploadStoryId\""));
        assertTrue(generic.contains("data-story-id=\"1\""));
        assertTrue(generic.contains("name=\"pageFiles\""));
        assertFalse(generic.contains("name=\"pageNumber\""));
        String scoped = mvc.perform(get("/admin/pages").param("chapterId", "7"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(scoped.contains("Truyện đúng"));
        assertTrue(scoped.contains("Chương 7"));
        assertTrue(scoped.contains("Trang tiếp theo dự kiến: 21."));
        assertFalse(scoped.contains("id=\"uploadStoryId\""));
        verify(pages).getChapterPages(7L);
    }
}
