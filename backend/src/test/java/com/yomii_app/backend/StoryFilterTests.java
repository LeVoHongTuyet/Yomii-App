package com.yomii_app.backend;

import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.service.StoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:story_filter;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class StoryFilterTests {
    @Autowired StoryRepository repository;
    @Autowired StoryService service;

    private void story(String title, String type, boolean chapters, String status, boolean published) {
        var story = new Story();
        story.setTitle(title);
        story.setType(type);
        story.setHasChapters(chapters);
        story.setStatus(status);
        story.setPublished(published);
        repository.saveAndFlush(story);
    }

    private List<String> titles(String format, String status, Boolean published) {
        return service.filterStoryPage("", null, format, status, published, 0)
                .map(Story::getTitle).getContent();
    }

    @Test void filtersCombineFormatStatusAndPublishing() {
        story("Tranh", "COMIC", true, "Đang cập nhật", true);
        story("Chữ", "NOVEL", true, "Hoàn thành", false);
        story("Ngắn", "NOVEL", false, "Hoàn thành", true);

        assertEquals(List.of("Tranh"), titles("comic", "", null));
        assertEquals(List.of("Ngắn", "Chữ"), titles("novel", "", null));
        assertEquals(List.of("Ngắn"), titles("short", "", null));
        assertEquals(List.of("Ngắn"), titles("novel", "Hoàn thành", true));
        assertEquals(List.of("Chữ"), titles("", "", false));
    }

    @Test void keywordWithSpecialCharactersIsLiteralWithAndWithoutFilters() {
        story("Giảm 50%", "COMIC", true, "Hoàn thành", true);
        story("Mục_A", "COMIC", true, "Hoàn thành", true);
        story("Ghi chú!", "COMIC", true, "Hoàn thành", true);
        story("Mục A", "COMIC", true, "Hoàn thành", true);
        story("Bản nháp 50%", "NOVEL", true, "Hoàn thành", false);

        for (String[] example : List.of(new String[]{"_a", "Mục_A"}, new String[]{"%", "Giảm 50%"},
                new String[]{"!", "Ghi chú!"})) {
            assertEquals(List.of(example[1]), service.filterStoryPage(example[0], null, "comic", "", true, 0)
                    .map(Story::getTitle).getContent());
        }
        assertEquals(List.of("Mục_A"), service.getStoryPage("_a", 0).map(Story::getTitle).getContent());
    }
}
