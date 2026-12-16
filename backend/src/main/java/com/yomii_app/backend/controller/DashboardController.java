package com.yomii_app.backend.controller;

import com.yomii_app.backend.repository.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {
    private final StoryRepository stories;
    private final ChapterRepository chapters;
    private final UserRepository users;
    private final CategoryRepository categories;

    public DashboardController(StoryRepository stories, ChapterRepository chapters,
                               UserRepository users, CategoryRepository categories) {
        this.stories = stories;
        this.chapters = chapters;
        this.users = users;
        this.categories = categories;
    }

    @GetMapping({"/admin", "/admin/", "/admin/dashboard", "/admin/dashboard.html"})
    public String getDashboardPage(Model model) {
        model.addAttribute("storyCount", stories.countByDeletedAtIsNull());
        model.addAttribute("chapterCount", chapters.countByDeletedAtIsNullAndStory_DeletedAtIsNull());
        model.addAttribute("userCount", users.countByDeletedAtIsNull());
        model.addAttribute("categoryCount", categories.countByDeletedAtIsNull());
        model.addAttribute("recentStories", stories.findTop5ByDeletedAtIsNullOrderByCreateAtDescIdDesc());
        return "admin/dashboard";
    }
}
