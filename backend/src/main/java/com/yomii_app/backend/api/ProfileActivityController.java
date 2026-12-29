package com.yomii_app.backend.api;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.ChapterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
public class ProfileActivityController {
    private final EntityManager entities;

    private final ReadingApiService reading;
    private final ChapterRepository chapters;

    @PutMapping("/api/v1/profile/favorites/{storyId}")
    @Transactional
    public boolean favorite(Authentication authentication, @PathVariable Long storyId, @RequestParam boolean enabled) {
        var story = reading.visibleStory(storyId);
        var user = activeUser(authentication, LockModeType.PESSIMISTIC_WRITE);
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

    public ProfileActivityController(EntityManager entities, ReadingApiService reading, ChapterRepository chapters) {
        this.reading = reading;
        this.entities = entities;
        this.chapters = chapters;
    }

    public record NewComment(
            @NotBlank(message = "Vui lòng nhập nội dung bình luận.")
            @Size(max = 255, message = "Bình luận tối đa 255 ký tự.") String content,
            Long parentId, Long chapterId) {}

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.community.CommentFilter filter;

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.community.NoticeService notices;

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.ai.AiCommentModerator moderator;

    @org.springframework.beans.factory.annotation.Autowired
    private com.yomii_app.backend.community.CommentGuard guard;

    @PostMapping("/api/v1/stories/{storyId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ReadingApiService.ReaderComment createComment(Authentication authentication, @PathVariable Long storyId,
                                                          @Valid @RequestBody NewComment request) {
        var user = activeUser(authentication, LockModeType.NONE);
        var story = reading.visibleStory(storyId);
        // Chống spam: quá nhiều bình luận trong một phút hoặc gửi lại đúng câu vừa gửi
        guard.check(user.getId(), request.content());
        var comment = new Comment();
        comment.setUser(user);
        comment.setStory(story);
        comment.setContent(request.content().strip());
        Comment parent = null;
        if (request.parentId() != null) {
            // GM15: trả lời một cấp; trả lời một câu trả lời thì gắn vào bình luận gốc
            parent = entities.find(Comment.class, request.parentId());
            if (parent == null || parent.getDeletedAt() != null || parent.getStory() == null
                    || !parent.getStory().getId().equals(storyId) || !Boolean.TRUE.equals(parent.getStatus())) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bình luận bạn trả lời không còn.");
            }
            if (parent.getParent() != null) parent = parent.getParent();
            comment.setParent(parent);
            comment.setChapter(parent.getChapter());
        } else if (request.chapterId() != null) {
            // GM20: bình luận cuối chương
            var chapter = reading.visibleChapter(request.chapterId());
            if (!chapter.getStory().getId().equals(storyId)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chương.");
            }
            comment.setChapter(chapter);
        }
        // GA14: có từ cấm thì ẩn ngay, chờ kiểm duyệt viên xem lại
        boolean blocked = filter.blocked(comment.getContent());
        comment.setStatus(!blocked);
        comment.setFlagged(blocked);
        if (blocked) comment.setModerationNote("Có từ cấm");
        entities.persist(comment);
        // AA1: lọt qua từ cấm thì AI xem lại ở luồng nền sau khi lưu
        if (!blocked) moderator.reviewLater(comment.getId());
        // Người được trả lời đã chặn người viết thì không báo
        boolean mutedByParent = parent != null && entities.createQuery("""
                        select count(b) from UserBlock b where b.blockerId = :owner and b.blockedId = :writer""", Long.class)
                .setParameter("owner", parent.getUser().getId()).setParameter("writer", user.getId()).getSingleResult() > 0;
        if (parent != null && !blocked && !mutedByParent && !parent.getUser().getId().equals(user.getId())) {
            String who = user.getUsername();
            String text = comment.getContent();
            notices.send(parent.getUser(), com.yomii_app.backend.entity.Notice.REPLY, who + " đã trả lời bình luận của bạn",
                    text.length() > 120 ? text.substring(0, 120) + "…" : text, storyId);
        }
        entities.flush(); // để có createAt từ @CreationTimestamp
        return reading.readerComment(comment);
    }

    // Người đọc chỉ xóa được bình luận của chính mình. Xóa mềm: bình luận vào thùng rác của admin.
    @DeleteMapping("/api/v1/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteComment(Authentication authentication, @PathVariable Long commentId) {
        var user = activeUser(authentication, LockModeType.NONE);
        var comment = entities.find(Comment.class, commentId, LockModeType.PESSIMISTIC_WRITE);
        if (comment == null || comment.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bình luận.");
        }
        if (!comment.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn chỉ xóa được bình luận của mình.");
        }
        comment.setDeletedAt(java.time.LocalDateTime.now());
    }

    @PutMapping("/api/v1/profile/reading-history/{chapterId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void rememberChapter(Authentication authentication, @PathVariable Long chapterId) {
        // Khóa người đọc để các yêu cầu đồng thời không tạo lịch sử trùng.
        var user = activeUser(authentication, LockModeType.PESSIMISTIC_WRITE);
        Long storyId = chapters.findPublicStoryIdForChapter(chapterId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chương."));
        var active = entities.createQuery("""
                select h from ReadingHistory h
                where h.user = :user and h.story.id = :storyId and h.deletedAt is null
                order by h.updateAt desc, h.id desc
                """, ReadingHistory.class).setParameter("user", user)
                .setParameter("storyId", storyId).setMaxResults(1).getResultList();
        var chapter = entities.getReference(Chapter.class, chapterId);
        if (active.isEmpty()) {
            var history = new ReadingHistory();
            history.setUser(user);
            history.setStory(entities.getReference(Story.class, storyId));
            history.setChapter(chapter);
            entities.persist(history);
        } else {
            var history = active.getFirst();
            if (history.getChapter() == null || !chapterId.equals(history.getChapter().getId())) {
                history.setChapter(chapter);
                history.setPageNumber(null);
                history.setReadPercent(null);
                history.setReadAt(System.currentTimeMillis());
            }
            history.setUpdateAt(java.time.LocalDateTime.now());
        }
    }

    private User activeUser(Authentication authentication, LockModeType lock) {
        var user = entities.find(User.class, authentication.getName(), lock);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại.");
        }
        return user;
    }

    public record FavoriteItem(Long storyId, String title, String author) {}
    // hidden: bình luận bị admin ẩn, người khác không thấy (GA4)
    public record CommentItem(Long commentId, Long storyId, String title, String content, boolean hidden) {}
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
                select c.id, s.id, s.title, c.content, case when c.status = true then false else true end
                from Comment c join c.story s
                where c.user.id = :id and c.deletedAt is null
                  and s.deletedAt is null and s.isPublished = true
                order by c.createAt desc
                """, CommentItem.class).setParameter("id", id).getResultList();
        return new Activity(favorites, comments);
    }
}
