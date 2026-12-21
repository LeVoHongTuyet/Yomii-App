package com.yomii_app.backend.api;

import jakarta.persistence.EntityManager;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.User;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ProfileActivityController {
    private final EntityManager entities;

    private final ReadingApiService reading;

    @PutMapping("/api/v1/profile/favorites/{storyId}")
    @Transactional
    public boolean favorite(Authentication authentication, @PathVariable Long storyId, @RequestParam boolean enabled) {
        var story = reading.visibleStory(storyId);
        var user = entities.find(User.class, authentication.getName());
        if (user == null || user.getDeletedAt() != null) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);
        }
        var existing = entities.createQuery("select f from Favorite f where f.user = :user and f.story = :story", Favorite.class)
                .setParameter("user", user).setParameter("story", story).getResultList();
        if (existing.isEmpty()) {
            if (enabled) {
                Favorite favorite = new Favorite();
                favorite.setUser(user);
                favorite.setStory(story);
                entities.persist(favorite);
            }
        } else {
            Favorite favorite = existing.get(0);
            if (enabled) favorite.setDeletedAt(null);
            else if (favorite.getDeletedAt() == null) favorite.setDeletedAt(java.time.LocalDateTime.now());
        }
        return enabled;
    }

    public ProfileActivityController(EntityManager entities, ReadingApiService reading) {
        this.reading = reading;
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
