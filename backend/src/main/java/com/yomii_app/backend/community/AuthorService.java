package com.yomii_app.backend.community;

import com.yomii_app.backend.entity.AuthorFollow;
import com.yomii_app.backend.entity.Notice;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

// GM18: tác giả xác định theo tên tác giả của truyện
@Service
public class AuthorService {
    private final EntityManager entities;
    private final NoticeService notices;

    public AuthorService(EntityManager entities, NoticeService notices) {
        this.entities = entities;
        this.notices = notices;
    }

    public static String key(String name) {
        return name == null ? "" : name.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public long followers(String name) {
        return entities.createQuery("select count(f) from AuthorFollow f where f.authorKey = :key", Long.class)
                .setParameter("key", key(name)).getSingleResult();
    }

    @Transactional(readOnly = true)
    public boolean following(String userId, String name) {
        return userId != null && entities.createQuery("""
                        select count(f) from AuthorFollow f where f.userId = :user and f.authorKey = :key""", Long.class)
                .setParameter("user", userId).setParameter("key", key(name)).getSingleResult() > 0;
    }

    @Transactional(readOnly = true)
    public List<AuthorFollow> followed(String userId) {
        return entities.createQuery("select f from AuthorFollow f where f.userId = :user order by f.createAt desc", AuthorFollow.class)
                .setParameter("user", userId).getResultList();
    }

    @Transactional
    public void follow(String userId, String name, boolean on) {
        String key = key(name);
        if (on) {
            if (!following(userId, name)) {
                // Lấy đúng cách viết tên trong truyện để hiện trong danh sách theo dõi
                String display = entities.createQuery("""
                                select s.authorName from Story s where lower(s.authorName) = :key and s.deletedAt is null""", String.class)
                        .setParameter("key", key).setMaxResults(1).getResultStream().findFirst().orElse(name.strip());
                entities.persist(new AuthorFollow(userId, key, display));
            }
        } else {
            entities.createQuery("delete from AuthorFollow f where f.userId = :user and f.authorKey = :key")
                    .setParameter("user", userId).setParameter("key", key).executeUpdate();
        }
    }

    // Truyện được công khai lần đầu: báo người theo dõi tác giả. Truyện có trước tính năng này (authorNotified null) thì bỏ qua.
    @Transactional
    public void storyPublished(Story story) {
        if (story == null || !Boolean.TRUE.equals(story.getPublished()) || !Boolean.FALSE.equals(story.getAuthorNotified())) return;
        story.setAuthorNotified(true);
        String key = key(story.getAuthorName());
        if (key.isEmpty()) return;
        List<User> users = entities.createQuery("""
                        select u from User u where u.deletedAt is null and u.id in
                        (select f.userId from AuthorFollow f where f.authorKey = :key)""", User.class)
                .setParameter("key", key).getResultList();
        notices.sendAll(users, Notice.AUTHOR, "Truyện mới của " + story.getAuthorName().strip(),
                "\"" + story.getTitle() + "\" vừa ra mắt.", story.getId());
    }
}
