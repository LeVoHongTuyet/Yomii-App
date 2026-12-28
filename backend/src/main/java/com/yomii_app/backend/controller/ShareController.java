package com.yomii_app.backend.controller;

import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.StoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import jakarta.servlet.http.HttpServletResponse;

// GM8: đường dẫn https để chia sẻ truyện. Mở trên điện thoại có cài app thì chuyển sang app (yomii://story/id),
// không có app thì vẫn xem được tên, tác giả, ảnh bìa và giới thiệu.
@Controller
public class ShareController {
    private final StoryRepository stories;
    private final jakarta.persistence.EntityManager entities;

    public ShareController(StoryRepository stories, jakarta.persistence.EntityManager entities) {
        this.stories = stories;
        this.entities = entities;
    }

    // GM25: danh sách đọc được chia sẻ. Mở app thì vào yomii://reading-list/{code}
    @GetMapping("/l/{code}")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public String list(@PathVariable String code, Model model, HttpServletResponse response) {
        var list = com.yomii_app.backend.api.ReadingListController.sharedList(entities, code);
        if (list == null) {
            response.setStatus(HttpStatus.NOT_FOUND.value());
            return "share/missing";
        }
        var items = com.yomii_app.backend.api.ReadingListController.stories(entities, list.getId());
        model.addAttribute("list", list);
        model.addAttribute("owner", com.yomii_app.backend.api.ReadingListController.ownerName(
                entities.find(com.yomii_app.backend.entity.User.class, list.getUserId())));
        model.addAttribute("stories", items.stream().limit(50).toList());
        model.addAttribute("total", items.size());
        model.addAttribute("covers", items.stream().limit(50).map(s -> absolute(s.getCoverImage())).toList());
        model.addAttribute("appLink", "yomii://reading-list/" + list.getCode());
        model.addAttribute("pageUrl", ServletUriComponentsBuilder.fromCurrentRequestUri().build().toUriString());
        return "share/list";
    }

    private static String absolute(String url) {
        if (url == null || !url.startsWith("/")) return url;
        return ServletUriComponentsBuilder.fromCurrentContextPath().path(url).build().toUriString();
    }

    @GetMapping("/s/{id}")
    public String share(@PathVariable String id, Model model, HttpServletResponse response) {
        Story story = null;
        if (id.matches("\\d{1,18}")) {
            story = stories.findById(Long.valueOf(id))
                    .filter(s -> s.getDeletedAt() == null && Boolean.TRUE.equals(s.getPublished()))
                    .orElse(null);
        }
        if (story == null) {
            response.setStatus(HttpStatus.NOT_FOUND.value());
            return "share/missing";
        }
        String cover = story.getCoverImage();
        if (cover != null && cover.startsWith("/")) {
            cover = ServletUriComponentsBuilder.fromCurrentContextPath().path(cover).build().toUriString();
        }
        String description = story.getDescription() == null ? "" : story.getDescription().strip();
        model.addAttribute("story", story);
        model.addAttribute("cover", cover);
        model.addAttribute("summary", description.length() > 300 ? description.substring(0, 297) + "..." : description);
        model.addAttribute("appLink", "yomii://story/" + story.getId());
        model.addAttribute("pageUrl", ServletUriComponentsBuilder.fromCurrentRequestUri().build().toUriString());
        return "share/story";
    }
}
