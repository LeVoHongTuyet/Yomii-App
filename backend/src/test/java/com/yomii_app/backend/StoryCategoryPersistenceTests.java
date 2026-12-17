package com.yomii_app.backend;

import com.yomii_app.backend.dto.request.StoryCreationRequest;
import com.yomii_app.backend.dto.request.StoryUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.service.CategoryService;
import com.yomii_app.backend.service.StoryService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:story_categories;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class StoryCategoryPersistenceTests {
    @Autowired StoryService service;
    @Autowired StoryRepository stories;
    @Autowired CategoryRepository categories;
    @Autowired CategoryService categoryService;
    @Autowired EntityManager entityManager;

    private Category category(String name, boolean active) {
        Category category = new Category();
        category.setName(name);
        category.setStatus(active);
        return categories.saveAndFlush(category);
    }

    private Long create(Set<Long> categoryIds) {
        var request = new StoryCreationRequest();
        request.setTitle("Truyện thử");
        request.setStatus("Đang cập nhật");
        request.setPublished(true);
        request.setCategoryIds(categoryIds);
        Long id = service.createStory(request).getId();
        entityManager.flush();
        entityManager.clear();
        return id;
    }

    @Test void savesMultipleCategoriesAndReplacesAssignmentsOnUpdate() {
        Long action = category("Hành động", true).getId();
        Long adventure = category("Phiêu lưu", true).getId();
        Long id = create(Set.of(action, adventure));
        assertEquals(Set.of(action, adventure), service.getStory(id).getCategoryIds());
        var update = new StoryUpdateRequest();
        update.setTitle("Tên mới");
        update.setStatus("Hoàn thành");
        update.setPublished(true);
        update.setCategoryIds(Set.of(adventure));
        service.updateStory(id, update);
        entityManager.flush();
        entityManager.clear();
        assertEquals(Set.of(adventure), service.getStory(id).getCategoryIds());
        assertEquals(2, categories.count());
    }

    @Test void deletingAndRestoringStoryPreservesCategoriesAndForceDeleteDoesNotDeleteSharedCategory() {
        Long category = category("Hành động", true).getId();
        Long first = create(Set.of(category));
        Long second = create(Set.of(category));
        service.deleteStory(first);
        entityManager.flush(); entityManager.clear();
        assertEquals(Set.of(category), service.getDeletedStories().getFirst().getCategoryIds());
        service.restoreStory(first);
        entityManager.flush(); entityManager.clear();
        assertEquals(Set.of(category), service.getStory(first).getCategoryIds());
        service.deleteStory(first);
        service.deleteForceStory(first);
        entityManager.flush(); entityManager.clear();
        assertFalse(stories.existsById(first));
        assertTrue(categories.existsById(category));
        assertEquals(Set.of(category), service.getStory(second).getCategoryIds());
    }

    @Test void onlyActiveCategoriesAreSelectableAndReferencedCategoriesCannotBePermanentlyDeleted() {
        Long active = category("Hành động", true).getId();
        category("Đang ẩn", false);
        Category removed = category("Đã xóa", true);
        categoryService.deleteCategory(removed.getId());
        entityManager.flush();
        assertEquals(Set.of(active), service.getSelectableCategories().stream()
                .map(Category::getId).collect(java.util.stream.Collectors.toSet()));
        create(Set.of(active));
        assertThrows(IllegalStateException.class, () -> categoryService.deleteCategory(active));
        assertNull(categories.findById(active).orElseThrow().getDeletedAt());
        assertTrue(categories.existsById(active));
    }
}
