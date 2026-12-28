package com.yomii_app.backend;

import com.yomii_app.backend.controller.DashboardController;
import com.yomii_app.backend.dto.request.*;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminLayoutTests {
    private static final String Q = Character.toString(34);
    private ThymeleafViewResolver views() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        resolver.setTemplateMode("HTML"); resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        var views = new ThymeleafViewResolver(); views.setTemplateEngine(engine);
        views.setCharacterEncoding("UTF-8"); return views;
    }

    @Controller
    static class LayoutFixture {
        @GetMapping("/layout/{page}")
        String render(@PathVariable("page") String page, Model model) {
            for (String key : List.of("stories", "chapters", "pages", "categories", "users", "comments", "favorites", "readingHistories"))
                model.addAttribute(key, List.of());
            model.addAttribute("today", LocalDate.now());
            Object form = switch (page) {
                case "stories" -> new StoryCreationRequest();
                case "chapters" -> new ChapterCreationRequest();
                case "categories" -> new CategoryCreationRequest();
                case "favorites" -> new FavoriteCreationRequest();
                default -> null;
            };
            if (form != null) model.addAttribute("createForm", form);
            boolean trash = page.endsWith("-trash");
            String section = trash ? page.substring(0, page.length() - "-trash".length()) : page;
            return "admin/" + section + (trash ? "/trash" : "/index");
        }
    }

    @Test void allListAndTrashPagesRenderSharedLayoutWithContextPath() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new LayoutFixture()).setViewResolvers(views()).build();
        for (String section : List.of("stories", "chapters", "pages", "categories", "users", "comments", "favorites", "reading-histories")) {
            for (String suffix : List.of("", "-trash")) {
                String html = mvc.perform(get("/yomiiapp/layout/" + section + suffix).contextPath("/yomiiapp"))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                assertTrue(html.contains("href=" + Q + "/yomiiapp/admin.css" + Q), section + suffix);
                assertTrue(html.contains("src=" + Q + "/yomiiapp/js/admin.js" + Q));
                assertEquals(1, html.split("id=" + Q + "adminSidebar" + Q, -1).length - 1);
                assertEquals(1, html.split("<header ", -1).length - 1);
                assertEquals(1, html.split("<footer ", -1).length - 1);
                assertTrue(html.matches("(?s).*class=" + Q + "nav-link[^" + Q + "]*active" + Q + "[^>]*href=" + Q + "/yomiiapp/admin/" + section + Q + ".*"));
                assertFalse(html.contains("logoutModal"));
                assertFalse(html.contains("th:replace"));
            }
        }
    }

    @Test void dashboardUsesLiveCountsAndRecentStoriesAndHandlesEmptyState() throws Exception {
        var stories = mock(StoryRepository.class); var chapters = mock(ChapterRepository.class);
        var users = mock(UserRepository.class); var categories = mock(CategoryRepository.class);
        when(stories.countByDeletedAtIsNull()).thenReturn(27L);
        when(chapters.countByDeletedAtIsNullAndStory_DeletedAtIsNull()).thenReturn(123L);
        when(users.countByDeletedAtIsNull()).thenReturn(45L);
        when(categories.countByDeletedAtIsNull()).thenReturn(9L);
        when(stories.findTop5ByDeletedAtIsNullOrderByCreateAtDescIdDesc()).thenReturn(List.of());
        var mvc = MockMvcBuilders.standaloneSetup(new DashboardController(stories, chapters, users, categories,
                mock(CommentRepository.class), mock(FavoriteRepository.class), mock(ReadingHistoryRepository.class),
                mock(com.yomii_app.backend.payment.AlertService.class)))
                .setViewResolvers(views()).build();
        String empty = mvc.perform(get("/admin/dashboard")).andExpect(status().isOk())
                .andExpect(model().attribute("storyCount", 27L)).andExpect(model().attribute("chapterCount", 123L))
                .andReturn().getResponse().getContentAsString();
        assertTrue(empty.contains("Chưa có truyện.")); assertFalse(empty.contains("Bên kia mùa hạ"));
        Story chaptered = new Story(); chaptered.setId(7L); chaptered.setTitle("Truyện từ database");
        Story standalone = new Story(); standalone.setId(8L); standalone.setHasChapters(false); standalone.setTitle("Tiểu thuyết liền mạch");
        when(stories.findTop5ByDeletedAtIsNullOrderByCreateAtDescIdDesc()).thenReturn(List.of(chaptered, standalone));
        String html = mvc.perform(get("/admin/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Truyện từ database"));
        assertTrue(html.contains("href=" + Q + "/admin/chapters?storyId=7" + Q));
        assertTrue(html.contains("href=" + Q + "/admin/chapters?storyId=8" + Q));
    }
}
