package com.yomii_app.backend;

import com.yomii_app.backend.dto.request.ChapterPageUpdateRequest;
import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.*;
import com.yomii_app.backend.service.*;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.support.TestPropertySourceUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.multipart.MultipartFile;
import javax.sql.DataSource;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ChapterPageBatchTests {
    @TempDir Path uploads;
    private AnnotationConfigApplicationContext context;
    private ChapterPageService service;
    private ChapterPageRepository pages;
    private ChapterRepository chapters;
    private StoryRepository stories;
    private Story story;
    private Chapter chapter;

    @TestConfiguration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackages = "com.yomii_app.backend.repository")
    @Import({ChapterPageService.class, FileUploadService.class})
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:pages_" + UUID.randomUUID()
                    + ";DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER", "sa", "");
        }
        @Bean LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource source) {
            var factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(source);
            factory.setPackagesToScan("com.yomii_app.backend.entity");
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "create-drop"));
            return factory;
        }
        @Bean PlatformTransactionManager transactionManager(EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }
    }

    @BeforeEach void setUp() {
        context = new AnnotationConfigApplicationContext();
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context,
                "app.upload-dir=" + uploads.toString().replace('\\', '/'));
        context.register(Config.class);
        context.refresh();
        service = context.getBean(ChapterPageService.class);
        pages = context.getBean(ChapterPageRepository.class);
        chapters = context.getBean(ChapterRepository.class);
        stories = context.getBean(StoryRepository.class);
        story = new Story();
        story.setTitle("Truyện A");
        story = stories.saveAndFlush(story);
        chapter = new Chapter();
        chapter.setTitle("Chương đầu");
        chapter.setChapterNumber(1L);
        chapter.setStory(story);
        chapter = chapters.saveAndFlush(chapter);
    }
    @AfterEach void close() { if (context != null) context.close(); }

    private MultipartFile image(String name, int color) throws Exception {
        var picture = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        picture.setRGB(0, 0, color);
        var output = new ByteArrayOutputStream();
        ImageIO.write(picture, "png", output);
        return new MockMultipartFile("pageFiles", name, "image/png", output.toByteArray());
    }
    private long savedFiles() throws Exception {
        try (var files = Files.walk(uploads)) { return files.filter(Files::isRegularFile).count(); }
    }

    @Test void startsFromOneWithOnlyTrashAndRestoresAtEnd() throws Exception {
        var old = new ChapterPage();
        old.setChapter(chapter);
        old.setPageNumber(20);
        old.setDeletedAt(LocalDateTime.now());
        pages.saveAndFlush(old);
        MultipartFile first = image("10.png", 0xff0000);
        MultipartFile second = image("2.png", 0x00ff00);
        var added = service.createChapterPages(story.getId(), chapter.getId(), List.of(first, second));
        assertEquals(List.of(1, 2), added.stream().map(ChapterPage::getPageNumber).toList());
        assertArrayEquals(first.getBytes(), Files.readAllBytes(uploads.resolve(added.get(0).getImageUrl().substring(9))));
        assertArrayEquals(second.getBytes(), Files.readAllBytes(uploads.resolve(added.get(1).getImageUrl().substring(9))));
        service.restoreChapterPage(old.getId());
        assertEquals(List.of(1, 2, 3), service.getChapterPages(chapter.getId()).stream().map(ChapterPage::getPageNumber).toList());
        assertEquals(old.getId(), service.getChapterPages(chapter.getId()).get(2).getId());
    }

    @Test void validatesEntireBatchBeforeWritingFilesOrRows() throws Exception {
        var bad = new MockMultipartFile("pageFiles", "bad.jpg", "image/jpeg", "not an image".getBytes());
        MultipartFile valid = image("1.png", 0);
        var error = assertThrows(IllegalArgumentException.class,
                () -> service.createChapterPages(story.getId(), chapter.getId(), List.of(valid, bad)));
        assertTrue(error.getMessage().contains("bad.jpg"));
        assertEquals(0, pages.count());
        assertEquals(0, savedFiles());
    }

    @Test void checksStoryChapterRelationshipAndDeletedParents() throws Exception {
        var files = List.of(image("1.png", 0));
        assertThrows(IllegalArgumentException.class,
                () -> service.createChapterPages(story.getId() + 1, chapter.getId(), files));
        chapter.setDeletedAt(LocalDateTime.now());
        chapters.saveAndFlush(chapter);
        assertThrows(IllegalArgumentException.class,
                () -> service.createChapterPages(story.getId(), chapter.getId(), files));
        assertEquals(0, pages.count());
        assertEquals(0, savedFiles());
    }

    @Test void databaseFailureRollsBackAllRowsAndRemovesUploadedFiles() throws Exception {
        new JdbcTemplate(context.getBean(DataSource.class)).execute(
                "alter table ChapterPage add constraint test_reject_page check (pageNumber < 2)");
        var files = List.of(image("1.png", 0), image("2.png", 0));
        assertThrows(IllegalStateException.class,
                () -> service.createChapterPages(story.getId(), chapter.getId(), files));
        assertEquals(0, pages.count());
        assertEquals(0, savedFiles());
    }

    @Test void simultaneousBatchesDoNotGetDuplicatePageNumbers() throws Exception {
        var files = List.of(image("1.png", 0), image("2.png", 0));
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> service.createChapterPages(story.getId(), chapter.getId(), files));
            var second = pool.submit(() -> service.createChapterPages(story.getId(), chapter.getId(), files));
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        assertEquals(List.of(1, 2, 3, 4), service.getChapterPages(chapter.getId()).stream().map(ChapterPage::getPageNumber).toList());
    }

    @Test void movingAndReplacingImagesKeepPageIdentityAndContinuousNumbers() throws Exception {
        var added = service.createChapterPages(story.getId(), chapter.getId(),
                List.of(image("1.png", 0), image("2.png", 0), image("3.png", 0)));
        service.deleteChapterPage(added.get(1).getId());
        service.moveChapterPage(added.get(2).getId(), "up");
        service.restoreChapterPage(added.get(1).getId());
        var ordered = service.getChapterPages(chapter.getId());
        assertEquals(added.get(2).getId(), ordered.get(0).getId());
        assertEquals(List.of(1, 2, 3), ordered.stream().map(ChapterPage::getPageNumber).toList());
        var request = new ChapterPageUpdateRequest();
        request.setChapterId(999L);
        request.setPageNumber(999);
        request.setImageUrl("/uploads/pages/replacement.png");
        var updated = service.updateChapterPage(ordered.get(0).getId(), request);
        assertEquals(chapter.getId(), updated.getChapter().getId());
        assertEquals(1, updated.getPageNumber());
        assertEquals("/uploads/pages/replacement.png", updated.getImageUrl());
    }
    @Test void deletingAllEightPagesRestartsUploadAtOne() throws Exception {
        List<MultipartFile> files = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            files.add(image(i + ".png", 0));
        }
        var oldPages = service.createChapterPages(story.getId(), chapter.getId(), files);
        assertEquals(9, service.getNextPageNumber(chapter.getId()));
        for (ChapterPage page : oldPages) {
            service.deleteChapterPage(page.getId());
        }
        assertTrue(service.getChapterPages(chapter.getId()).isEmpty());
        assertEquals(1, service.getNextPageNumber(chapter.getId()));
        var newPages = service.createChapterPages(story.getId(), chapter.getId(),
                List.of(image("new1.png", 0), image("new2.png", 0)));
        assertEquals(List.of(1, 2), newPages.stream().map(ChapterPage::getPageNumber).toList());
        service.restoreChapterPage(oldPages.get(0).getId());
        var restored = service.getChapterPages(chapter.getId());
        assertEquals(List.of(1, 2, 3), restored.stream().map(ChapterPage::getPageNumber).toList());
        assertEquals(oldPages.get(0).getId(), restored.get(2).getId());
        service.restoreChapterPage(oldPages.get(0).getId());
        assertEquals(3, service.getChapterPages(chapter.getId()).size());
    }

    @Test void deletingOnePageCompactsTheRemainingPagesBeforeAppending() throws Exception {
        var added = service.createChapterPages(story.getId(), chapter.getId(),
                List.of(image("1.png", 0), image("2.png", 0), image("3.png", 0), image("4.png", 0)));
        service.deleteChapterPage(added.get(1).getId());
        var remaining = service.getChapterPages(chapter.getId());
        assertEquals(List.of(1, 2, 3), remaining.stream().map(ChapterPage::getPageNumber).toList());
        assertEquals(added.get(2).getId(), remaining.get(1).getId());
        assertEquals(4, service.getNextPageNumber(chapter.getId()));
        var next = service.createChapterPages(story.getId(), chapter.getId(), List.of(image("5.png", 0)));
        assertEquals(4, next.get(0).getPageNumber());
    }

    @Test void replacingAndPermanentlyDeletingAPageRemovesOldImageFiles() throws Exception {
        var page = service.createChapterPages(story.getId(), chapter.getId(), List.of(image("1.png", 0))).get(0);
        Path original = uploads.resolve(page.getImageUrl().substring(9));
        String replacement = context.getBean(FileUploadService.class).saveImage(image("2.png", 0xff), "pages");
        var request = new ChapterPageUpdateRequest();
        request.setImageUrl(replacement);
        service.updateChapterPage(page.getId(), request);
        assertFalse(Files.exists(original));
        assertEquals(1, savedFiles());

        service.deleteChapterPage(page.getId());
        assertEquals(1, savedFiles(), "Trang trong thùng rác phải giữ ảnh để khôi phục");
        service.deleteForceChapterPage(page.getId());
        assertEquals(0, savedFiles());
    }

    @Test void imageStillUsedByAnotherPageIsKept() throws Exception {
        var page = service.createChapterPages(story.getId(), chapter.getId(), List.of(image("1.png", 0))).get(0);
        var shared = new ChapterPage();
        shared.setChapter(chapter);
        shared.setImageUrl(page.getImageUrl());
        shared.setPageNumber(2);
        pages.saveAndFlush(shared);
        service.deleteChapterPage(page.getId());
        service.deleteForceChapterPage(page.getId());
        assertEquals(1, savedFiles());
    }
}
