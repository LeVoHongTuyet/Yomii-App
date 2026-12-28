package com.yomii_app.backend.api;

import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.CommentLike;
import com.yomii_app.backend.entity.CommentReport;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Bình luận của người đọc trong app: danh sách có sắp xếp, trả lời, thích, báo cáo và tự xóa bình luận của mình.
// Trả lời chỉ một cấp: trả lời một câu trả lời thì gắn vào bình luận gốc của nó.
@Service
public class CommentApiService {
    @PersistenceContext
    private EntityManager entities;

    private final ReadingApiService reading;

    public CommentApiService(ReadingApiService reading) {
        this.reading = reading;
    }

    public record CommentView(Long id, Long parentId, String username, String displayName, String avatar,
                              String content, LocalDateTime createdAt, boolean edited, long likeCount,
                              long replyCount, boolean liked, boolean mine) {}

    // total: mọi bình luận đang hiện của truyện (cả trả lời); threads: số bình luận gốc, để biết còn trang sau không
    public record CommentPage(List<CommentView> items, long total, long threads, int page, boolean hasMore) {}

    public record LikeResult(boolean liked, long likeCount) {}

    // Bình luận đang hiện: chưa xóa, chưa bị ẩn, người viết còn tài khoản
    private static final String VISIBLE = "c.deletedAt is null and c.status = true and c.user.deletedAt is null";

    @Transactional(readOnly = true)
    public CommentPage list(Long storyId, String sort, int page, int size, String viewerId) {
        reading.visibleStory(storyId);
        int limit = Math.clamp(size, 1, 50);
        int current = Math.max(page, 0);
        int first = (int) Math.min((long) current * limit, Integer.MAX_VALUE);
        // all: theo thứ tự đăng như đọc một cuộc trò chuyện; top: nhiều lượt thích trước; new: mới đăng trước
        String order = switch (sort == null ? "" : sort) {
            case "top" -> "(select count(l) from CommentLike l where l.comment = c) desc, c.createAt desc, c.id desc";
            case "new" -> "c.createAt desc, c.id desc";
            default -> "c.createAt asc, c.id asc";
        };
        var rows = entities.createQuery("""
                select c from Comment c join fetch c.user
                where c.story.id = :id and c.parent is null and %s
                order by %s
                """.formatted(VISIBLE, order), Comment.class)
                .setParameter("id", storyId).setFirstResult(first).setMaxResults(limit).getResultList();
        long threads = entities.createQuery("""
                select count(c) from Comment c where c.story.id = :id and c.parent is null and %s
                """.formatted(VISIBLE), Long.class).setParameter("id", storyId).getSingleResult();
        long total = entities.createQuery("""
                select count(c) from Comment c left join c.parent p left join p.user pu
                where c.story.id = :id and %s
                  and (p is null or (p.deletedAt is null and p.status = true and pu.deletedAt is null))
                """.formatted(VISIBLE), Long.class).setParameter("id", storyId).getSingleResult();
        return new CommentPage(views(rows, viewerId), total, threads, current, (long) first + rows.size() < threads);
    }

    @Transactional(readOnly = true)
    public List<CommentView> replies(Long commentId, String viewerId) {
        var parent = visibleComment(commentId);
        var rows = entities.createQuery("""
                select c from Comment c join fetch c.user
                where c.parent = :parent and %s
                order by c.createAt asc, c.id asc
                """.formatted(VISIBLE), Comment.class)
                .setParameter("parent", parent).setMaxResults(200).getResultList();
        return views(rows, viewerId);
    }

    @Transactional
    public CommentView create(Long storyId, String content, Long parentId, String userId) {
        var user = activeUser(userId, LockModeType.NONE);
        var story = reading.visibleStory(storyId);
        Comment parent = null;
        if (parentId != null) {
            parent = visibleComment(parentId);
            if (!parent.getStory().getId().equals(story.getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bình luận không thuộc truyện này.");
            }
            if (parent.getParent() != null) parent = parent.getParent();
        }
        var comment = new Comment();
        comment.setUser(user);
        comment.setStory(story);
        comment.setParent(parent);
        comment.setContent(content.strip());
        comment.setStatus(true);
        entities.persist(comment);
        entities.flush();
        return view(comment, 0, 0, false, userId);
    }

    @Transactional
    public void delete(Long commentId, String userId) {
        var comment = visibleComment(commentId);
        if (!comment.getUser().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn chỉ xóa được bình luận của mình.");
        }
        comment.setDeletedAt(LocalDateTime.now());
    }

    @Transactional
    public LikeResult like(Long commentId, String userId, boolean enabled) {
        // Khóa người dùng để hai lần bấm cùng lúc không tạo hai lượt thích
        var user = activeUser(userId, LockModeType.PESSIMISTIC_WRITE);
        var comment = visibleComment(commentId);
        var existing = entities.createQuery(
                        "select l from CommentLike l where l.comment = :comment and l.user = :user", CommentLike.class)
                .setParameter("comment", comment).setParameter("user", user).getResultList();
        if (enabled && existing.isEmpty()) {
            var like = new CommentLike();
            like.setComment(comment);
            like.setUser(user);
            entities.persist(like);
        } else if (!enabled) {
            existing.forEach(entities::remove);
        }
        entities.flush();
        return new LikeResult(enabled, likeCounts(List.of(commentId)).getOrDefault(commentId, 0L));
    }

    @Transactional
    public void report(Long commentId, String userId, String reason) {
        var user = activeUser(userId, LockModeType.PESSIMISTIC_WRITE);
        var comment = visibleComment(commentId);
        if (comment.getUser().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không thể báo cáo bình luận của chính mình.");
        }
        boolean reported = !entities.createQuery(
                        "select r.id from CommentReport r where r.comment = :comment and r.user = :user", Long.class)
                .setParameter("comment", comment).setParameter("user", user).getResultList().isEmpty();
        if (reported) return;
        var report = new CommentReport();
        report.setComment(comment);
        report.setUser(user);
        report.setReason(reason == null || reason.isBlank() ? null : reason.strip());
        entities.persist(report);
    }

    private List<CommentView> views(List<Comment> rows, String viewerId) {
        if (rows.isEmpty()) return List.of();
        var ids = rows.stream().map(Comment::getId).toList();
        var likes = likeCounts(ids);
        Map<Long, Long> replies = new HashMap<>();
        entities.createQuery("""
                select c.parent.id, count(c) from Comment c
                where c.parent.id in :ids and %s group by c.parent.id
                """.formatted(VISIBLE), Object[].class).setParameter("ids", ids).getResultList()
                .forEach(row -> replies.put((Long) row[0], (Long) row[1]));
        Set<Long> liked = new HashSet<>();
        if (viewerId != null) {
            liked.addAll(entities.createQuery(
                            "select l.comment.id from CommentLike l where l.user.id = :user and l.comment.id in :ids", Long.class)
                    .setParameter("user", viewerId).setParameter("ids", ids).getResultList());
        }
        return rows.stream().map(c -> view(c, likes.getOrDefault(c.getId(), 0L),
                replies.getOrDefault(c.getId(), 0L), liked.contains(c.getId()), viewerId)).toList();
    }

    private Map<Long, Long> likeCounts(List<Long> ids) {
        Map<Long, Long> counts = new HashMap<>();
        entities.createQuery("""
                select l.comment.id, count(l) from CommentLike l where l.comment.id in :ids group by l.comment.id
                """, Object[].class).setParameter("ids", ids).getResultList()
                .forEach(row -> counts.put((Long) row[0], (Long) row[1]));
        return counts;
    }

    private CommentView view(Comment c, long likes, long replies, boolean liked, String viewerId) {
        User user = c.getUser();
        String name = String.join(" ", java.util.stream.Stream.of(user.getLastName(), user.getFirstName())
                .filter(part -> part != null && !part.isBlank()).map(String::strip).toList());
        // Sửa sau khi đăng vài giây mới tính là đã chỉnh sửa (lúc tạo hai mốc thời gian có thể lệch nhau chút ít)
        boolean edited = c.getCreateAt() != null && c.getUpdateAt() != null
                && Duration.between(c.getCreateAt(), c.getUpdateAt()).toSeconds() > 5;
        return new CommentView(c.getId(), c.getParent() == null ? null : c.getParent().getId(), user.getUsername(),
                name.isEmpty() ? null : name, absolute(user.getAvatarImage()), c.getContent(), c.getCreateAt(),
                edited, likes, replies, liked, user.getId().equals(viewerId));
    }

    private Comment visibleComment(Long id) {
        var comment = entities.find(Comment.class, id);
        if (comment == null || comment.getDeletedAt() != null || !Boolean.TRUE.equals(comment.getStatus())
                || comment.getUser() == null || comment.getUser().getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bình luận.");
        }
        reading.visibleStory(comment.getStory().getId());
        return comment;
    }

    private User activeUser(String id, LockModeType lock) {
        var user = entities.find(User.class, id, lock);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại.");
        }
        return user;
    }

    // Trả địa chỉ đầy đủ để app tải ảnh trực tiếp
    private static String absolute(String url) {
        if (url == null || url.isBlank() || !url.startsWith("/")) return url;
        return ServletUriComponentsBuilder.fromCurrentContextPath().path(url).build().toUriString();
    }
}
