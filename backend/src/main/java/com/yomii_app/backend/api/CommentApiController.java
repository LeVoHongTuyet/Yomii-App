package com.yomii_app.backend.api;

import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.CommentLike;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

// GM15: trả lời và thích bình luận; GM20: bình luận cuối chương
@RestController
@RequestMapping("/api/v1")
public class CommentApiController {
    private final ReadingApiService reading;
    private final EntityManager entities;

    public CommentApiController(ReadingApiService reading, EntityManager entities) {
        this.reading = reading;
        this.entities = entities;
    }

    @GetMapping("/comments/{id}/replies")
    @Transactional(readOnly = true)
    public List<ReadingApiService.ReaderComment> replies(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size, Authentication authentication) {
        return reading.replies(id, page, size, ReadingApiController.viewer(authentication));
    }

    @GetMapping("/chapters/{id}/comments")
    @Transactional(readOnly = true)
    public List<ReadingApiService.ReaderComment> chapterComments(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "10") int size,
                                                                 Authentication authentication) {
        return reading.chapterComments(id, page, size, ReadingApiController.viewer(authentication));
    }

    public record LikeState(Long commentId, int likes, boolean liked) {}

    @PutMapping("/comments/{id}/like")
    @Transactional
    public LikeState like(@PathVariable Long id, Authentication authentication) {
        return setLike(id, authentication, true);
    }

    @DeleteMapping("/comments/{id}/like")
    @Transactional
    public LikeState unlike(@PathVariable Long id, Authentication authentication) {
        return setLike(id, authentication, false);
    }

    private LikeState setLike(Long id, Authentication authentication, boolean like) {
        User user = entities.find(User.class, authentication.getName());
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        // Khóa bình luận để đếm lượt thích đúng khi nhiều người bấm cùng lúc
        Comment comment = entities.find(Comment.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (comment == null || comment.getDeletedAt() != null || !Boolean.TRUE.equals(comment.getStatus())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bình luận.");
        }
        List<CommentLike> existing = entities.createQuery("""
                        select l from CommentLike l where l.comment.id = :id and l.userId = :user""", CommentLike.class)
                .setParameter("id", id).setParameter("user", user.getId()).getResultList();
        if (like && existing.isEmpty()) {
            entities.persist(new CommentLike(comment, user.getId()));
            comment.setLikeCount(comment.getLikeCount() + 1);
        } else if (!like && !existing.isEmpty()) {
            existing.forEach(entities::remove);
            comment.setLikeCount(Math.max(0, comment.getLikeCount() - existing.size()));
        }
        return new LikeState(id, comment.getLikeCount(), like);
    }
}
