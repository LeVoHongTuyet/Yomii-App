package com.yomii_app.backend.api;

import jakarta.persistence.EntityManager;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ProfileActivityController {
    private final EntityManager entities;

    public ProfileActivityController(EntityManager entities) {
        this.entities = entities;
    }

    public record FavoriteItem(Long storyId, String title, String author) {}
    public record CommentItem(Long storyId, String title, String content) {}
    public record Activity(List<FavoriteItem> favorites, List<CommentItem> comments) {}

    @GetMapping("/api/v1/profile/activity")
    @Transactional(readOnly = true)
    public Activity activity(Authentication authentication) {
        String id = authentication.getName();
        var favorites = entities.createQuery("""
                select s.id, s.title, s.authorName from Favorite f join f.story s
                where f.user.id = :id and f.deletedAt is null
                  and s.deletedAt is null and s.isPublished = true
                order by f.createAt desc
                """, FavoriteItem.class).setParameter("id", id).getResultList();
        var comments = entities.createQuery("""
                select s.id, s.title, c.content from Comment c join c.story s
                where c.user.id = :id and c.deletedAt is null and c.status = true
                  and s.deletedAt is null and s.isPublished = true
                order by c.createAt desc
                """, CommentItem.class).setParameter("id", id).getResultList();
        return new Activity(favorites, comments);
    }
}
