package com.yomii_app.backend.community;

import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

// Chống spam bình luận: giới hạn số bình luận mỗi phút và chặn gửi lại đúng nội dung vừa gửi
@Service
public class CommentGuard {
    public static final int PER_MINUTE = 5;
    public static final int REPEAT_MINUTES = 10;

    private final EntityManager entities;

    public CommentGuard(EntityManager entities) {
        this.entities = entities;
    }

    public void check(String userId, String content) {
        LocalDateTime now = LocalDateTime.now();
        long recent = entities.createQuery("""
                        select count(c) from Comment c where c.user.id = :user and c.createAt > :since""", Long.class)
                .setParameter("user", userId).setParameter("since", now.minusMinutes(1)).getSingleResult();
        if (recent >= PER_MINUTE) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Bạn bình luận hơi nhanh, chờ một phút rồi gửi tiếp nhé.");
        }
        long same = entities.createQuery("""
                        select count(c) from Comment c where c.user.id = :user and c.createAt > :since
                          and c.deletedAt is null and lower(c.content) = :content""", Long.class)
                .setParameter("user", userId).setParameter("since", now.minusMinutes(REPEAT_MINUTES))
                .setParameter("content", normalize(content)).getSingleResult();
        if (same > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bạn vừa gửi bình luận này rồi.");
        }
    }

    static String normalize(String content) {
        return content == null ? "" : content.strip().toLowerCase(java.util.Locale.ROOT);
    }
}
