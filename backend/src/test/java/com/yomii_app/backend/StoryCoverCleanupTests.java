package com.yomii_app.backend;

import com.yomii_app.backend.dto.request.StoryUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.service.StoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:story_covers;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads-covers"
})
class StoryCoverCleanupTests {
    @Autowired StoryService service;
    @Autowired StoryRepository stories;
    @Autowired CategoryRepository categories;

    private final Path covers = Path.of("target/test-uploads-covers/covers");

    private Path file(String name) throws IOException {
        Files.createDirectories(covers);
        return Files.write(covers.resolve(name), new byte[]{1});
    }

    @Test void replacingAndPermanentlyDeletingAStoryRemovesItsCovers() throws Exception {
        var category = new Category();
        category.setName("Thể loại");
        category.setStatus(true);
        categories.save(category);
        String oldName = UUID.randomUUID() + ".png";
        String newName = UUID.randomUUID() + ".png";
        Path oldFile = file(oldName);
        Path newFile = file(newName);
        var story = new Story();
        story.setTitle("Truyện A");
        story.setCoverImage("/uploads/covers/" + oldName);
        stories.save(story);

        var request = new StoryUpdateRequest();
        request.setTitle("Truyện A");
        request.setStatus("Đang cập nhật");
        request.setPublished(false);
        request.setType("COMIC");
        request.setHasChapters(true);
        request.setCategoryIds(Set.of(category.getId()));
        request.setCoverImage("/uploads/covers/" + newName);
        service.updateStory(story.getId(), request);
        assertFalse(Files.exists(oldFile));
        assertTrue(Files.exists(newFile));

        var saved = stories.findById(story.getId()).orElseThrow();
        saved.setDeletedAt(LocalDateTime.now());
        stories.save(saved);
        service.deleteForceStory(story.getId());
        assertFalse(Files.exists(newFile));
    }
}
