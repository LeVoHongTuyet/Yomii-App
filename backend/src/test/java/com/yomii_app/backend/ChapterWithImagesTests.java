package com.yomii_app.backend;

import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

// Không dùng @Transactional để kiểm tra việc hoàn tác khi ảnh lỗi
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:chapter_images;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads-chapter-images"
})
@WithMockUser(roles = "ADMIN")
class ChapterWithImagesTests {
    @Autowired WebApplicationContext context;
    @Autowired StoryRepository stories;
    @Autowired ChapterRepository chapters;
    @Autowired ChapterPageRepository pages;
    MockMvc mvc;
    Story comic;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        comic = new Story();
        comic.setTitle("Truyện tranh");
        comic.setType("COMIC");
        comic.setHasChapters(true);
        stories.saveAndFlush(comic);
    }

    @AfterEach void clean() {
        pages.deleteAll();
        chapters.deleteAll();
        stories.deleteAll();
    }

    private void createChapter(MockMultipartFile... files) throws Exception {
        var request = multipart("/admin/chapters");
        for (var file : files) request.file(file);
        mvc.perform(request.with(csrf()).param("storyId", comic.getId().toString())
                .param("title", "Chương một").param("chapterNumber", "1").param("published", "true"));
    }

    private MockMultipartFile image(String name) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new MockMultipartFile("pageFiles", name, "image/png", bytes.toByteArray());
    }

    @Test void comicChapterIsCreatedTogetherWithItsImages() throws Exception {
        createChapter(image("1.png"), image("2.png"));
        assertEquals(1, chapters.count());
        assertEquals(2, pages.count());
    }

    @Test void badImageLeavesNoChapterBehind() throws Exception {
        createChapter(image("1.png"), new MockMultipartFile("pageFiles", "x.png", "image/png", "abc".getBytes()));
        assertEquals(0, chapters.count());
        assertEquals(0, pages.count());
    }
}
