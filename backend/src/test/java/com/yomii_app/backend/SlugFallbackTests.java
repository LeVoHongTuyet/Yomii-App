package com.yomii_app.backend;

import com.yomii_app.backend.dto.request.CategoryCreationRequest;
import com.yomii_app.backend.dto.request.StoryCreationRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.service.CategoryService;
import com.yomii_app.backend.service.StoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Q8: tên không có chữ Latin hay số vẫn có slug dùng được, không rỗng hay "-2"
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:slug_fallback;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class SlugFallbackTests {
    @Autowired StoryService storyService;
    @Autowired CategoryService categoryService;
    @Autowired CategoryRepository categories;

    @Test void storyTitleWithoutLatinLettersGetsFallbackSlug() {
        Category category = new Category();
        category.setName("Văn học");
        category.setSlug("van-hoc");
        category.setStatus(true);
        categories.saveAndFlush(category);

        assertEquals("truyen", storyService.createStory(story("ヨミ物語", category)).getSlug());
        assertEquals("truyen-2", storyService.createStory(story("夢の話", category)).getSlug());
        // Tên tiếng Việt trùng slug dự phòng vẫn được đánh số tiếp
        assertEquals("truyen-3", storyService.createStory(story("Truyện", category)).getSlug());
        assertEquals("pepper-carrot", storyService.createStory(story("Pepper&Carrot", category)).getSlug());
    }

    @Test void categoryNameWithoutLatinLettersGetsFallbackSlug() {
        assertEquals("the-loai", categoryService.createCategory(category("漫画")).getSlug());
        assertEquals("the-loai-2", categoryService.createCategory(category("★★★")).getSlug());
        assertEquals("phieu-luu", categoryService.createCategory(category("Phiêu lưu")).getSlug());
    }

    private static StoryCreationRequest story(String title, Category category) {
        var request = new StoryCreationRequest();
        request.setTitle(title);
        request.setStatus("Đang cập nhật");
        request.setPublished(false);
        request.setType("NOVEL");
        request.setHasChapters(true);
        request.setCategoryIds(Set.of(category.getId()));
        return request;
    }

    private static CategoryCreationRequest category(String name) {
        var request = new CategoryCreationRequest();
        request.setName(name);
        request.setStatus(true);
        return request;
    }
}
